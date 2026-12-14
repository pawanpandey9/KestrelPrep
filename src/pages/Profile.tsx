import { useState, useEffect, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import SidebarLayout from '../components/SidebarLayout'
import DailyStreakCard, { type StreakStatus } from '../components/DailyStreakCard'
import { apiFetch } from '../utils/api'

function Profile() {
  const navigate = useNavigate()

  const savedUser = localStorage.getItem('user')
  const loggedInUser = savedUser ? JSON.parse(savedUser) : null
  const token = localStorage.getItem('token') || ''

  // ── State ──────────────────────────────────────────────────────────────────
  const [name, setName] = useState(loggedInUser?.name || '')
  const [username, setUsername] = useState(loggedInUser?.username || '')
  const [role, setRole] = useState(loggedInUser?.targetRole || '')
  const [initialStreak, setInitialStreak] = useState<StreakStatus | null>(null)

  // Profile image: we store the object-URL created from the fetched blob
  const [profileImage, setProfileImage] = useState('')
  const [imageUploading, setImageUploading] = useState(false)

  // Resume
  const [resume, setResume] = useState<File | null>(null)
  const [savedResumeName, setSavedResumeName] = useState('')
  const [resumeUploading, setResumeUploading] = useState(false)
  const [viewLoading, setViewLoading] = useState(false)
  const [downloadLoading, setDownloadLoading] = useState(false)

  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)

  // Keep a revocable object-URL so we can free it when a new image is set
  const imageObjectUrlRef = useRef<string>('')

  // ── Fetch profile metadata + image from backend on mount ──────────────────
  useEffect(() => {
    if (!loggedInUser || !token) {
      setLoading(false)
      return
    }

    const fetchProfile = async () => {
      try {
        let tz = 'UTC'
        try {
          tz = Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC'
        } catch {
          tz = 'UTC'
        }
        const metaRes = await apiFetch(`/api/profile/me?tz=${encodeURIComponent(tz)}`)

        if (!metaRes.ok) throw new Error('Failed to load profile')
        const meta = await metaRes.json()

        // Sync name / username / role / streak from DB (source of truth)
        setName(meta.name || loggedInUser.name || '')
        setUsername(meta.username || loggedInUser.username || '')
        setRole(meta.targetRole || loggedInUser.targetRole || '')
        setSavedResumeName(meta.resumeName || (meta.resumeId ? 'resume.pdf' : ''))
        if (meta.streak) {
          setInitialStreak(meta.streak)
        }

        // Fetch profile image if the user has one
        if (meta.profileImageId) {
          const imgRes = await apiFetch('/api/profile/image')
          if (imgRes.ok) {
            const blob = await imgRes.blob()
            const url = URL.createObjectURL(blob)
            // Free any previous object URL
            if (imageObjectUrlRef.current) {
              URL.revokeObjectURL(imageObjectUrlRef.current)
            }
            imageObjectUrlRef.current = url
            setProfileImage(url)
          }
        }
      } catch (err) {
        console.error('Failed to load profile:', err)
      } finally {
        setLoading(false)
      }
    }

    fetchProfile()

    // Clean up object URL when component unmounts
    return () => {
      if (imageObjectUrlRef.current) {
        URL.revokeObjectURL(imageObjectUrlRef.current)
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // ── Handlers ───────────────────────────────────────────────────────────────
  const handleProfileImageChange = async (
    event: React.ChangeEvent<HTMLInputElement>
  ) => {
    const file = event.target.files?.[0]
    if (!file) return

    if (!file.type.startsWith('image/')) {
      alert('Please select an image file.')
      return
    }

    if (file.size > 5 * 1024 * 1024) {
      alert('Profile picture must be smaller than 5MB.')
      return
    }

    setImageUploading(true)

    try {
      const formData = new FormData()
      formData.append('file', file)

      const res = await apiFetch('/api/profile/image', {
        method: 'POST',
        body: formData,
      })

      if (!res.ok) {
        const err = await res.json().catch(() => ({}))
        throw new Error(err.error || 'Upload failed')
      }

      // Show the selected image immediately as a local preview
      if (imageObjectUrlRef.current) {
        URL.revokeObjectURL(imageObjectUrlRef.current)
      }
      const url = URL.createObjectURL(file)
      imageObjectUrlRef.current = url
      setProfileImage(url)

      alert('Profile picture saved to MongoDB!')
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : String(err)
      alert('Image upload failed: ' + message)
    } finally {
      setImageUploading(false)
    }
  }

  const handleResumeChange = (
    event: React.ChangeEvent<HTMLInputElement>
  ) => {
    const file = event.target.files?.[0]
    if (!file) return

    const allowedTypes = [
      'application/pdf',
      'application/msword',
      'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
    ]

    if (!allowedTypes.includes(file.type)) {
      alert('Please upload a PDF, DOC, or DOCX file.')
      return
    }

    if (file.size > 10 * 1024 * 1024) {
      alert('Resume must be smaller than 10MB.')
      return
    }

    setResume(file)
  }

  const handleViewResume = async () => {
    if (!token) return

    // Open tab immediately in user gesture to avoid browser popup blockers
    const newTab = window.open('about:blank', '_blank')

    setViewLoading(true)
    try {
      const res = await apiFetch('/api/profile/resume', {
        headers: { Authorization: `Bearer ${token}` },
      })

      if (!res.ok) {
        if (newTab) newTab.close()
        throw new Error('Failed to retrieve resume')
      }

      const blob = await res.blob()
      const contentType = blob.type || 'application/pdf'
      const fileBlob = new Blob([blob], { type: contentType })
      const url = URL.createObjectURL(fileBlob)

      if (newTab) {
        newTab.location.href = url
      } else {
        window.open(url, '_blank')
      }

      // Clean up object URL after new tab has loaded
      setTimeout(() => URL.revokeObjectURL(url), 60000)
    } catch (err: unknown) {
      if (newTab) newTab.close()
      const message = err instanceof Error ? err.message : String(err)
      alert('Unable to view resume: ' + message)
    } finally {
      setViewLoading(false)
    }
  }

  const handleDownloadResume = async () => {
    if (!token) return

    setDownloadLoading(true)
    try {
      const res = await apiFetch('/api/profile/resume')

      if (!res.ok) {
        throw new Error('Failed to download resume')
      }

      const blob = await res.blob()
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = savedResumeName || 'resume.pdf'
      document.body.appendChild(a)
      a.click()
      document.body.removeChild(a)
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : String(err)
      alert('Unable to download resume: ' + message)
    } finally {
      setDownloadLoading(false)
    }
  }

  const handleSave = async () => {
    if (!loggedInUser) {
      navigate('/login')
      return
    }

    if (!name.trim()) {
      alert('Please enter your name.')
      return
    }

    if (!role) {
      alert('Please select your target role.')
      return
    }

    if (!resume && !savedResumeName) {
      alert('Please upload your resume.')
      return
    }

    setSaving(true)

    try {
      // 1. Upload resume if a new one was selected
      if (resume) {
        setResumeUploading(true)
        const formData = new FormData()
        formData.append('file', resume)

        const res = await apiFetch('/api/profile/resume', {
          method: 'POST',
          body: formData,
        })

        if (!res.ok) {
          const err = await res.json().catch(() => ({}))
          throw new Error(err.error || 'Resume upload failed')
        }

        const data = await res.json()
        setSavedResumeName(data.resumeName || resume.name)
        setResume(null)
        setResumeUploading(false)
      }

      // 2. Save name + username + targetRole to backend
      const updateRes = await apiFetch('/api/profile/update', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          name: name.trim(),
          username: username.trim().replace(/^@/, '').toLowerCase(),
          targetRole: role,
        }),
      })

      if (!updateRes.ok) {
        const errBody = await updateRes.json().catch(() => ({}))
        throw new Error(errBody.error || 'Failed to save profile')
      }

      const savedProfile = await updateRes.json()

      // 3. Update localStorage so the rest of the UI stays in sync
      const updatedUser = {
        ...loggedInUser,
        name: savedProfile.name || name.trim(),
        username: savedProfile.username || username.trim().replace(/^@/, '').toLowerCase(),
        targetRole: savedProfile.targetRole || role,
      }
      localStorage.setItem('user', JSON.stringify(updatedUser))

      alert('Profile saved successfully!')
      navigate('/dashboard')
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : String(err)
      alert('Save failed: ' + message)
    } finally {
      setSaving(false)
      setResumeUploading(false)
    }
  }

  // ── Guards ─────────────────────────────────────────────────────────────────
  if (!loggedInUser) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 px-6 text-slate-900 dark:bg-slate-950 dark:text-white">
        <div className="text-center">
          <h1 className="text-2xl font-bold">Please login first</h1>
          <button
            onClick={() => navigate('/login')}
            className="mt-6 rounded-lg bg-slate-900 px-6 py-3 text-sm font-semibold text-white hover:bg-slate-800 dark:bg-white dark:text-slate-900 dark:hover:bg-slate-200"
          >
            Go to Login
          </button>
        </div>
      </div>
    )
  }

  if (loading) {
    return (
      <SidebarLayout>
        <main className="mx-auto max-w-4xl px-6 py-10">
          <div className="flex items-center justify-center py-24">
            <div className="h-8 w-8 animate-spin rounded-full border-2 border-slate-300 border-t-indigo-600" />
            <p className="ml-3 text-sm text-slate-500 dark:text-slate-400">
              Loading your profile…
            </p>
          </div>
        </main>
      </SidebarLayout>
    )
  }

  // ── Render ─────────────────────────────────────────────────────────────────
  return (
    <SidebarLayout>
      <main className="mx-auto max-w-4xl px-6 py-10">

        {/* PAGE HEADER */}

        <div>
          <button
            onClick={() => navigate('/dashboard')}
            className="text-sm font-medium text-slate-500 transition hover:text-slate-900 dark:text-slate-400 dark:hover:text-white"
          >
            ← Back to Dashboard
          </button>

          <p className="mt-8 text-sm font-medium text-indigo-600 dark:text-indigo-400">
            Account
          </p>

          <h1 className="mt-2 text-3xl font-bold tracking-tight">
            Profile
          </h1>

          <p className="mt-2 text-slate-500 dark:text-slate-400">
            Manage your personal information and interview profile.
          </p>
        </div>


        {/* DAILY CHECK-IN STREAK */}

        <div className="mt-8">
          <DailyStreakCard initialStreak={initialStreak} />
        </div>


        {/* PROFILE CARD */}

        <div className="mt-8 rounded-xl border border-slate-200 bg-white shadow-sm dark:border-slate-800 dark:bg-slate-900">

          {/* PROFILE PHOTO */}

          <div className="border-b border-slate-100 p-6 dark:border-slate-800">

            <h2 className="font-semibold">
              Profile picture
            </h2>

            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
              Add a professional picture to your profile.
            </p>

            <div className="mt-6 flex items-center gap-5">

              {profileImage ? (
                <div className="relative h-20 w-20 flex-shrink-0">
                  <img
                    src={profileImage}
                    alt="Profile"
                    className="h-20 w-20 rounded-full border border-slate-200 object-cover dark:border-slate-700"
                  />
                  {imageUploading && (
                    <div className="absolute inset-0 flex items-center justify-center rounded-full bg-black/40">
                      <svg
                        className="h-6 w-6 animate-spin text-white"
                        xmlns="http://www.w3.org/2000/svg"
                        fill="none"
                        viewBox="0 0 24 24"
                      >
                        <circle
                          className="opacity-25"
                          cx="12"
                          cy="12"
                          r="10"
                          stroke="currentColor"
                          strokeWidth="4"
                        />
                        <path
                          className="opacity-75"
                          fill="currentColor"
                          d="M4 12a8 8 0 018-8v4a4 4 0 00-4 4H4z"
                        />
                      </svg>
                    </div>
                  )}
                </div>
              ) : (
                <div className="relative h-20 w-20 flex-shrink-0">
                  <div className="flex h-20 w-20 items-center justify-center rounded-full bg-slate-100 text-2xl dark:bg-slate-800">
                    👤
                  </div>
                  {imageUploading && (
                    <div className="absolute inset-0 flex items-center justify-center rounded-full bg-black/40">
                      <svg
                        className="h-6 w-6 animate-spin text-white"
                        xmlns="http://www.w3.org/2000/svg"
                        fill="none"
                        viewBox="0 0 24 24"
                      >
                        <circle
                          className="opacity-25"
                          cx="12"
                          cy="12"
                          r="10"
                          stroke="currentColor"
                          strokeWidth="4"
                        />
                        <path
                          className="opacity-75"
                          fill="currentColor"
                          d="M4 12a8 8 0 018-8v4a4 4 0 00-4 4H4z"
                        />
                      </svg>
                    </div>
                  )}
                </div>
              )}

              <div>

                <label className="inline-block cursor-pointer rounded-lg border border-slate-200 px-4 py-2.5 text-sm font-medium text-slate-700 transition hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800">

                  {imageUploading
                    ? 'Uploading…'
                    : profileImage
                      ? 'Change picture'
                      : 'Upload picture'}

                  <input
                    type="file"
                    accept="image/*"
                    onChange={handleProfileImageChange}
                    className="hidden"
                    disabled={imageUploading}
                  />

                </label>

                <p className="mt-2 text-xs text-slate-400">
                  JPG or PNG · Maximum 5MB · Saved to MongoDB
                </p>

              </div>

            </div>

          </div>


          {/* PERSONAL INFORMATION */}

          <div className="border-b border-slate-100 p-6 dark:border-slate-800">

            <h2 className="font-semibold">
              Personal information
            </h2>

            <div className="mt-6 grid gap-6 md:grid-cols-2">

              {/* NAME */}

              <div>
                <label className="text-sm font-medium text-slate-700 dark:text-slate-300">
                  Full name
                </label>

                <input
                  type="text"
                  value={name}
                  onChange={(event) =>
                    setName(event.target.value)
                  }
                  placeholder="Enter your full name"
                  className="mt-2 w-full rounded-lg border border-slate-200 bg-white px-4 py-3 text-sm outline-none transition focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
                />
              </div>


              {/* EMAIL */}

              <div>
                <label className="text-sm font-medium text-slate-700 dark:text-slate-300">
                  Email
                </label>

                <input
                  type="email"
                  value={loggedInUser.email || ''}
                  disabled
                  className="mt-2 w-full cursor-not-allowed rounded-lg border border-slate-200 bg-slate-100 px-4 py-3 text-sm text-slate-500 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-400"
                />
              </div>


              {/* USERNAME */}

              <div className="md:col-span-2">
                <label className="text-sm font-medium text-slate-700 dark:text-slate-300">
                  Public Username
                </label>

                <div className="mt-2 flex items-center rounded-lg border border-slate-200 bg-white px-4 focus-within:border-indigo-500 dark:border-slate-700 dark:bg-slate-950">
                  <span className="select-none text-sm font-medium text-slate-400">@</span>
                  <input
                    type="text"
                    value={username}
                    onChange={(event) =>
                      setUsername(event.target.value.replace(/\s+/g, '_').toLowerCase())
                    }
                    placeholder="your_username"
                    className="w-full bg-transparent py-3 pl-1 text-sm outline-none dark:text-white"
                  />
                </div>

                <p className="mt-1.5 text-xs text-slate-400">
                  Other candidates can search your @username in the navbar to view your target role, streak, and interview activity.
                </p>
              </div>

            </div>

          </div>


          {/* INTERVIEW PROFILE */}

          <div className="border-b border-slate-100 p-6 dark:border-slate-800">

            <h2 className="font-semibold">
              Interview profile
            </h2>

            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
              Your target role helps KestrelPrep generate relevant questions.
            </p>

            <div className="mt-6">

              <label className="text-sm font-medium text-slate-700 dark:text-slate-300">
                Target job role
              </label>

              <select
                value={role}
                onChange={(event) =>
                  setRole(event.target.value)
                }
                className="mt-2 w-full rounded-lg border border-slate-200 bg-white px-4 py-3 text-sm outline-none transition focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
              >

                <option value="">
                  Select a role
                </option>

                <option value="Technology">
                  Technology
                </option>

                <option value="Mechanical">
                  Mechanical
                </option>

                <option value="CA / Finance">
                  CA / Finance
                </option>

                <option value="Sales">
                  Sales
                </option>

              </select>

            </div>

          </div>


          {/* RESUME */}

          <div className="p-6">

            <h2 className="font-semibold">
              Resume
            </h2>

            <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
              Upload your resume so future interviews can be personalized.
            </p>

            <div className="mt-6">

              <label className="text-sm font-medium text-slate-700 dark:text-slate-300">
                Upload resume
              </label>

              <input
                type="file"
                accept=".pdf,.doc,.docx"
                onChange={handleResumeChange}
                className="mt-2 block w-full rounded-lg border border-slate-200 bg-white p-3 text-sm text-slate-600 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-300"
              />

              {savedResumeName ? (
                <div className="mt-4 rounded-lg border border-emerald-200 bg-emerald-50 p-4 dark:border-emerald-900/50 dark:bg-emerald-950/20">
                  <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-2">
                        <p className="text-xs font-medium text-emerald-600 dark:text-emerald-400">
                          Current resume (saved in MongoDB)
                        </p>
                        <span className="text-xs font-semibold text-emerald-600 dark:text-emerald-400">
                          ✓
                        </span>
                      </div>

                      <p className="mt-1 break-all text-sm font-semibold text-slate-800 dark:text-slate-100">
                        {savedResumeName}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        type="button"
                        onClick={handleViewResume}
                        disabled={viewLoading}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-300 bg-white px-3 py-1.5 text-xs font-medium text-emerald-700 shadow-sm transition hover:bg-emerald-50 disabled:opacity-60 dark:border-emerald-800 dark:bg-slate-900 dark:text-emerald-300 dark:hover:bg-slate-800"
                      >
                        {viewLoading ? (
                          <>
                            <svg className="h-3.5 w-3.5 animate-spin" viewBox="0 0 24 24" fill="none">
                              <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" />
                              <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8v4a4 4 0 00-4 4H4z" />
                            </svg>
                            Opening…
                          </>
                        ) : (
                          <>
                            <svg className="h-3.5 w-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M15 12a3 3 0 11-6 0 3 3 0 016 0z" />
                              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M2.458 12C3.732 7.943 7.523 5 12 5c4.478 0 8.268 2.943 9.542 7-1.274 4.057-5.064 7-9.542 7-4.477 0-8.268-2.943-9.542-7z" />
                            </svg>
                            View Resume
                          </>
                        )}
                      </button>

                      <button
                        type="button"
                        onClick={handleDownloadResume}
                        disabled={downloadLoading}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-medium text-white shadow-sm transition hover:bg-emerald-700 disabled:opacity-60 dark:bg-emerald-600 dark:hover:bg-emerald-500"
                      >
                        {downloadLoading ? (
                          <>
                            <svg className="h-3.5 w-3.5 animate-spin" viewBox="0 0 24 24" fill="none">
                              <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" />
                              <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8v4a4 4 0 00-4 4H4z" />
                            </svg>
                            Downloading…
                          </>
                        ) : (
                          <>
                            <svg className="h-3.5 w-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M4 16v1a3 3 0 003 3h10a3 3 0 003-3v-1m-4-4l-4 4m0 0l-4-4m4 4V4" />
                            </svg>
                            Download Resume
                          </>
                        )}
                      </button>
                    </div>
                  </div>
                </div>
              ) : (
                <div className="mt-4 rounded-lg border border-dashed border-slate-200 bg-slate-50 px-4 py-3 dark:border-slate-800 dark:bg-slate-900/50">
                  <p className="text-sm text-slate-500 dark:text-slate-400">
                    No resume uploaded
                  </p>
                </div>
              )}

              {resume && (
                <p className="mt-3 text-sm text-indigo-600 dark:text-indigo-400">
                  New file selected: {resume.name}
                </p>
              )}

              <p className="mt-2 text-xs text-slate-400">
                PDF, DOC or DOCX · Maximum 10MB · Saved to MongoDB
              </p>

            </div>

          </div>

        </div>


        {/* ACTIONS */}

        <div className="mt-6 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">

          <button
            onClick={() => navigate('/dashboard')}
            className="rounded-lg border border-slate-200 px-5 py-3 text-sm font-medium text-slate-700 transition hover:bg-slate-100 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
          >
            Cancel
          </button>

          <button
            onClick={handleSave}
            disabled={saving}
            className="rounded-lg bg-indigo-600 px-6 py-3 text-sm font-semibold text-white transition hover:bg-indigo-700 disabled:opacity-60"
          >
            {saving
              ? resumeUploading
                ? 'Uploading resume…'
                : 'Saving…'
              : 'Save changes'}
          </button>

        </div>

      </main>
    </SidebarLayout>
  )
}

export default Profile