import { Link } from 'react-router-dom'

function Hero() {
  return (
    <section className="relative overflow-hidden px-6 pb-24 pt-20 text-slate-900 transition-colors lg:pb-32 lg:pt-28 dark:text-white">

      {/* Background Glow */}
      <div className="pointer-events-none absolute left-1/2 top-0 -z-10 h-125 w-175 -translate-x-1/2 rounded-full bg-violet-600/10 blur-3xl" />

      <div className="mx-auto max-w-7xl">

        {/* Hero Content */}
        <div className="mx-auto max-w-4xl text-center">

          {/* Badge */}
          <div className="mx-auto inline-flex items-center gap-2 rounded-full border border-violet-500/20 bg-violet-500/10 px-4 py-2 text-sm text-violet-700 dark:text-violet-300">
            <span className="h-2 w-2 animate-pulse rounded-full bg-violet-400" />
            AI-Powered Interview Preparation
          </div>

          {/* Heading */}
          <h1 className="mt-8 text-5xl font-bold tracking-tight md:text-7xl lg:text-8xl">

            Prepare.
            <span className="block bg-linear-to-r from-violet-400 via-purple-300 to-cyan-400 bg-clip-text text-transparent">
              Practice. Perform.
            </span>

          </h1>

          {/* Description */}
          <p className="mx-auto mt-7 max-w-2xl text-base leading-7 text-slate-600 md:text-lg md:leading-8 dark:text-slate-400">
            Practice realistic interviews with an AI interviewer
            designed around your target career. Improve your answers,
            build confidence, and become interview-ready.
          </p>

          {/* Buttons */}
          <div className="mt-9 flex flex-col items-center justify-center gap-4 sm:flex-row">

            <Link
              to="/login"
              className="group w-full rounded-xl bg-slate-900 px-7 py-3.5 font-semibold text-white shadow-xl transition hover:-translate-y-1 hover:bg-slate-800 sm:w-auto dark:bg-white dark:text-slate-950 dark:hover:bg-slate-200"
            >
              Start Your Interview
              <span className="ml-2 transition group-hover:ml-3">
                →
              </span>
            </Link>

            <a
              href="#roles"
              className="w-full rounded-xl border border-slate-200 bg-white px-7 py-3.5 font-semibold text-slate-900 transition hover:-translate-y-1 hover:border-slate-300 hover:bg-slate-50 sm:w-auto dark:border-slate-700 dark:bg-slate-900/50 dark:text-white dark:hover:border-slate-500 dark:hover:bg-slate-800"
            >
              Explore Roles
            </a>

          </div>

        </div>

        {/* AI Interview Preview */}
        <div className="mx-auto mt-20 max-w-5xl">

          <div className="relative overflow-hidden rounded-3xl border border-white/10 bg-slate-900/80 p-2 shadow-2xl shadow-violet-950/30 backdrop-blur-xl">

            {/* Fake Browser Header */}
            <div className="flex items-center gap-2 px-4 py-3">

              <div className="h-2.5 w-2.5 rounded-full bg-red-400/70" />
              <div className="h-2.5 w-2.5 rounded-full bg-yellow-400/70" />
              <div className="h-2.5 w-2.5 rounded-full bg-green-400/70" />

              <div className="ml-4 h-6 flex-1 rounded-md bg-slate-800/70" />

            </div>

            {/* Interview Preview */}
            <div className="grid gap-3 rounded-2xl bg-slate-950 p-4 md:grid-cols-3">

              {/* AI Interviewer */}
              <div className="relative flex min-h-70 items-center justify-center overflow-hidden rounded-2xl border border-slate-800 bg-linear-to-br from-slate-900 to-slate-950 md:col-span-2">

                <div className="absolute inset-0 bg-violet-500/5" />

                <div className="relative text-center">

                  <div className="mx-auto flex h-28 w-28 items-center justify-center rounded-full border border-violet-400/20 bg-linear-to-br from-violet-500/20 to-cyan-400/10 text-5xl shadow-xl shadow-violet-500/10">
                    🤖
                  </div>

                  <h3 className="mt-5 text-xl font-semibold">
                    AI Interviewer
                  </h3>

                  <div className="mt-2 flex items-center justify-center gap-2 text-sm text-green-400">
                    <span className="h-2 w-2 animate-pulse rounded-full bg-green-400" />
                    Interview in progress
                  </div>

                </div>

              </div>

              {/* Question Panel */}
              <div className="rounded-2xl border border-slate-800 bg-slate-900 p-6">

                <div className="flex items-center justify-between">

                  <p className="text-xs font-medium uppercase tracking-wider text-slate-500">
                    Question 01
                  </p>

                  <span className="rounded-full bg-violet-500/10 px-2.5 py-1 text-xs text-violet-300">
                    Technical
                  </span>

                </div>

                <h3 className="mt-6 text-lg font-semibold leading-7">
                  Tell me about a challenging project you have worked on.
                </h3>

                <div className="mt-8 rounded-xl border border-slate-800 bg-slate-950 p-4">

                  <div className="flex items-center gap-3">

                    <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-violet-500/10">
                      🎤
                    </div>

                    <div>
                      <p className="text-xs text-slate-500">
                        AI is listening
                      </p>

                      <div className="mt-1 flex gap-1">

                        <span className="h-1.5 w-1.5 rounded-full bg-violet-400" />
                        <span className="h-1.5 w-1.5 rounded-full bg-violet-400" />
                        <span className="h-1.5 w-1.5 rounded-full bg-violet-400" />
                        <span className="h-1.5 w-1.5 rounded-full bg-violet-400" />

                      </div>

                    </div>

                  </div>

                </div>

              </div>

            </div>

          </div>

        </div>

        {/* Trust / Features */}
        <div className="mx-auto mt-12 grid max-w-3xl grid-cols-2 gap-6 text-center md:grid-cols-4">

          <div>
            <p className="text-xl font-bold text-slate-900 dark:text-white">4+</p>
            <p className="mt-1 text-xs text-slate-500">
              Career Roles
            </p>
          </div>

          <div>
            <p className="text-xl font-bold text-slate-900 dark:text-white">AI</p>
            <p className="mt-1 text-xs text-slate-500">
              Adaptive Questions
            </p>
          </div>

          <div>
            <p className="text-xl font-bold text-slate-900 dark:text-white">Voice</p>
            <p className="mt-1 text-xs text-slate-500">
              Interview Practice
            </p>
          </div>

          <div>
            <p className="text-xl font-bold text-slate-900 dark:text-white">24/7</p>
            <p className="mt-1 text-xs text-slate-500">
              Practice Anytime
            </p>
          </div>

        </div>

      </div>
    </section>
  )
}

export default Hero