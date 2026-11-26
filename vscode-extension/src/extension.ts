import * as vscode from 'vscode'

interface ClaimResponse {
  success: boolean
  ideToken: string
  sessionId: string
  userEmail: string
  message: string
}

let statusBarItem: vscode.StatusBarItem

async function performConnect(context: vscode.ExtensionContext, code: string) {
  const config = vscode.workspace.getConfiguration('kestrelprep')
  const serverUrl = config.get<string>('serverUrl') || 'http://localhost:8080'

  await vscode.window.withProgress(
    {
      location: vscode.ProgressLocation.Notification,
      title: `Connecting to KestrelPrep session (${code})...`,
      cancellable: false,
    },
    async () => {
      try {
        const response = await fetch(`${serverUrl}/api/interview/ide/claim`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
          },
          body: JSON.stringify({
            pairingCode: code.trim(),
            deviceName: 'VS Code (' + process.platform + ')',
          }),
        })

        const data = (await response.json()) as Partial<ClaimResponse> & { error?: string }

        if (!response.ok || !data.ideToken) {
          throw new Error(data.error || 'Failed to authenticate pairing code.')
        }

        await context.globalState.update('kestrelprep_ide_token', data.ideToken)
        await context.globalState.update('kestrelprep_session_id', data.sessionId)
        await context.globalState.update('kestrelprep_user_email', data.userEmail)

        updateStatusBar(context)

        vscode.window.showInformationMessage(
          `Connected to KestrelPrep AI Interview! You can now share active code files with your AI Interviewer.`
        )
      } catch (err: unknown) {
        const message = err instanceof Error ? err.message : String(err)
        vscode.window.showErrorMessage(`KestrelPrep Connection failed: ${message}`)
      }
    }
  )
}

export function activate(context: vscode.ExtensionContext) {
  // Create status bar item
  statusBarItem = vscode.window.createStatusBarItem(vscode.StatusBarAlignment.Right, 100)
  statusBarItem.command = 'kestrelprep.connect'
  context.subscriptions.push(statusBarItem)
  updateStatusBar(context)

  // URI Handler: triggers on vscode://kestrelprep.kestrelprep-ide/connect?code=KP-XXXX
  const uriHandler = vscode.window.registerUriHandler({
    handleUri(uri: vscode.Uri) {
      try {
        const params = new URLSearchParams(uri.query)
        const code = params.get('code')
        if (code) {
          performConnect(context, code)
        }
      } catch (e) {
        console.error('Failed to parse URI:', e)
      }
    },
  })
  context.subscriptions.push(uriHandler)

  // Command: Connect with pairing code
  const connectCmd = vscode.commands.registerCommand('kestrelprep.connect', async () => {
    const existingToken = context.globalState.get<string>('kestrelprep_ide_token')
    if (existingToken) {
      const choice = await vscode.window.showInformationMessage(
        'Already connected to KestrelPrep. Do you want to reconnect with a new code?',
        'Reconnect',
        'Disconnect',
        'Cancel'
      )
      if (choice === 'Disconnect') {
        await disconnectSession(context)
        return
      } else if (choice !== 'Reconnect') {
        return
      }
    }

    const code = await vscode.window.showInputBox({
      title: 'Connect to KestrelPrep AI Interview',
      prompt: 'Enter the 6-character Pairing Code shown on your KestrelPrep Interview page (e.g. KP-A9B2)',
      placeHolder: 'KP-XXXX',
      validateInput: (text) => {
        if (!text || text.trim().length < 4) {
          return 'Please enter a valid pairing code.'
        }
        return null
      },
    })

    if (!code) return
    await performConnect(context, code)
  })

  // Command: Share entire active file
  const shareFileCmd = vscode.commands.registerCommand('kestrelprep.shareFile', async () => {
    const editor = vscode.window.activeTextEditor
    if (!editor) {
      vscode.window.showWarningMessage('No open file to share.')
      return
    }

    const doc = editor.document
    const fileName = doc.fileName.split(/[\\/]/).pop() || 'solution.txt'
    const language = doc.languageId || 'plaintext'
    const content = doc.getText()

    await sendCodeToInterview(context, fileName, language, content)
  })

  // Command: Share selected code
  const shareSelectionCmd = vscode.commands.registerCommand('kestrelprep.shareSelection', async () => {
    const editor = vscode.window.activeTextEditor
    if (!editor) {
      vscode.window.showWarningMessage('No active editor found.')
      return
    }

    const selection = editor.selection
    const doc = editor.document
    const content = editor.document.getText(selection)

    if (!content.trim()) {
      vscode.window.showWarningMessage('Please highlight some code first, or use Share Active File.')
      return
    }

    const fileName = (doc.fileName.split(/[\\/]/).pop() || 'snippet.txt') + ' (selection)'
    const language = doc.languageId || 'plaintext'

    await sendCodeToInterview(context, fileName, language, content)
  })

  // Command: Disconnect
  const disconnectCmd = vscode.commands.registerCommand('kestrelprep.disconnect', async () => {
    await disconnectSession(context)
  })

  // Command: Open Interview Web App
  const openWebCmd = vscode.commands.registerCommand('kestrelprep.openWeb', () => {
    vscode.env.openExternal(vscode.Uri.parse('http://localhost:5173/interview'))
  })

  context.subscriptions.push(connectCmd, shareFileCmd, shareSelectionCmd, disconnectCmd, openWebCmd)
}

async function sendCodeToInterview(
  context: vscode.ExtensionContext,
  fileName: string,
  language: string,
  content: string
) {
  const ideToken = context.globalState.get<string>('kestrelprep_ide_token')
  if (!ideToken) {
    const action = await vscode.window.showWarningMessage(
      'Not connected to a KestrelPrep interview session.',
      'Connect Now'
    )
    if (action === 'Connect Now') {
      vscode.commands.executeCommand('kestrelprep.connect')
    }
    return
  }

  const config = vscode.workspace.getConfiguration('kestrelprep')
  const serverUrl = config.get<string>('serverUrl') || 'http://localhost:8080'

  try {
    const response = await fetch(`${serverUrl}/api/interview/ide/share`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-IDE-Token': ideToken,
      },
      body: JSON.stringify({
        fileName,
        language,
        content,
      }),
    })

    const data = (await response.json()) as { success?: boolean; error?: string }

    if (!response.ok || !data.success) {
      throw new Error(data.error || 'Failed to share code.')
    }

    vscode.window.showInformationMessage(
      `Shared "${fileName}" with KestrelPrep AI Interviewer! Your interviewer and Gemini AI have received the code.`
    )
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : String(err)
    vscode.window.showErrorMessage(`Failed to share code: ${message}`)
  }
}

async function disconnectSession(context: vscode.ExtensionContext) {
  await context.globalState.update('kestrelprep_ide_token', undefined)
  await context.globalState.update('kestrelprep_session_id', undefined)
  await context.globalState.update('kestrelprep_user_email', undefined)
  updateStatusBar(context)
  vscode.window.showInformationMessage('Disconnected from KestrelPrep interview session.')
}

function updateStatusBar(context: vscode.ExtensionContext) {
  const token = context.globalState.get<string>('kestrelprep_ide_token')
  if (token) {
    statusBarItem.text = '$(pass-filled) KestrelPrep: Connected'
    statusBarItem.tooltip = 'Connected to KestrelPrep AI Interview. Click to manage.'
    statusBarItem.backgroundColor = undefined
    statusBarItem.show()
  } else {
    statusBarItem.text = '$(plug) KestrelPrep: Offline'
    statusBarItem.tooltip = 'Click to connect to KestrelPrep AI Interview with pairing code.'
    statusBarItem.backgroundColor = undefined
    statusBarItem.show()
  }
}

export function deactivate() {}
