# KestrelPrep VS Code Extension

Official companion extension for **KestrelPrep AI Interviewer**. Connect your VS Code editor directly to your live interview session to share code snippets, active files, and get instant Gemini AI reviews.

---

## Features

- **Instant 1-Click Code Sharing**: Send your active editor file or selected code block directly into your active KestrelPrep interview session.
- **Secure Pairing**: Connect with a 6-character ephemeral pairing code generated in your interview browser window. Zero passwords or credentials required.
- **Gemini AI Code Review**: Interviewer automatically receives your code and runs an in-depth Gemini technical review (time & space complexity, edge cases, and strengths).
- **Zero Cost**: Works with free standard endpoints and your browser session.

---

## How to Use

1. Start an interview in **KestrelPrep** (e.g., `http://localhost:5173/interview`).
2. Look at the **VS Code Integration** section on the interview page and copy your 6-character **Pairing Code** (e.g. `KP-8X2F`).
3. In VS Code, press `Ctrl+Shift+P` (or `Cmd+Shift+P` on macOS) and run:
   ```
   KestrelPrep: Connect to Interview Session
   ```
4. Enter your pairing code and press **Enter**.
5. Once connected, open any file (e.g., Python, TypeScript, Java, C++) and run:
   - `KestrelPrep: Share Active File to Interview` (or right-click in editor and select **Share File with KestrelPrep**).
   - Or highlight specific lines and select **Share Selection with KestrelPrep**.
6. Switch back to your KestrelPrep browser window: your code will appear live in the session, ready to be reviewed by Gemini AI!

---

## Installation & Development

To test the extension locally in VS Code:
1. Open this `vscode-extension` folder in VS Code.
2. Run `npm install` and `npm run compile`.
3. Press `F5` to open a new **Extension Development Host** window with the extension loaded.
4. Or package as `.vsix`:
   ```bash
   npx @vscode/vsce package
   code --install-extension kestrelprep-ide-1.0.0.vsix
   ```
