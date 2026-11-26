import { useNavigate } from 'react-router-dom'

const roles = [
  {
    id: 'tech',
    title: 'Technology',
    description:
      'Practice programming, DSA, Java, databases, backend and system design questions.',
    topics: ['Java', 'DSA', 'SQL', 'System Design'],
  },
  {
    id: 'mechanical',
    title: 'Mechanical',
    description:
      'Prepare for technical interviews covering design, manufacturing and engineering concepts.',
    topics: ['CAD', 'Manufacturing', 'Design', 'Materials'],
  },
  {
    id: 'ca',
    title: 'CA / Finance',
    description:
      'Practice accounting, taxation, auditing and finance-related interview questions.',
    topics: ['Accounting', 'Taxation', 'Auditing', 'Finance'],
  },
  {
    id: 'sales',
    title: 'Sales',
    description:
      'Prepare for sales interviews focused on communication, negotiation and customer handling.',
    topics: ['Communication', 'Negotiation', 'Strategy', 'Customers'],
  },
  {
    id: 'datascience',
    title: 'Data Science & AI',
    description:
      'Master Machine Learning, Python, Neural Networks, Statistics, and AI system design.',
    topics: ['Machine Learning', 'Python', 'Deep Learning', 'Statistics'],
  },
]

function RoleCards() {
  const navigate = useNavigate()

  const handleRoleSelect = (role: (typeof roles)[number]) => {
    navigate('/setup', {
      state: {
        role: role.id,
        roleName: role.title,
      },
    })
  }

  return (
    <main className="min-h-screen bg-slate-50 px-6 py-12 text-slate-900 transition-colors dark:bg-slate-950 dark:text-white">

      <div className="mx-auto max-w-6xl">

        {/* HEADER */}

        <div className="max-w-2xl">

          <p className="text-sm font-medium text-indigo-600 dark:text-indigo-400">
            Interview practice
          </p>

          <h1 className="mt-2 text-3xl font-bold tracking-tight md:text-4xl">
            Choose your interview role
          </h1>

          <p className="mt-3 text-base leading-7 text-slate-500 dark:text-slate-400">
            Select the role you are preparing for. KestrelPrep will
            use your selection to generate relevant interview questions.
          </p>

        </div>


        {/* ROLE GRID */}

        <div className="mt-10 grid gap-5 md:grid-cols-2">

          {roles.map((role) => (

            <button
              key={role.id}
              type="button"
              onClick={() => handleRoleSelect(role)}
              className="group text-left"
            >

              <div className="h-full rounded-xl border border-slate-200 bg-white p-6 shadow-sm transition duration-200 hover:-translate-y-0.5 hover:border-indigo-300 hover:shadow-md dark:border-slate-800 dark:bg-slate-900 dark:hover:border-indigo-500/50">

                {/* TOP */}

                <div className="flex items-start justify-between gap-4">

                  <div>

                    <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-indigo-50 text-sm font-bold text-indigo-600 dark:bg-indigo-500/10 dark:text-indigo-400">
                      {role.title === 'Technology' && '01'}
                      {role.title === 'Mechanical' && '02'}
                      {role.title === 'CA / Finance' && '03'}
                      {role.title === 'Sales' && '04'}
                      {role.title === 'Data Science & AI' && '05'}
                    </div>

                    <h2 className="mt-5 text-xl font-semibold">
                      {role.title}
                    </h2>

                  </div>

                  <span className="text-lg text-slate-300 transition group-hover:translate-x-1 group-hover:text-indigo-500 dark:text-slate-700">
                    →
                  </span>

                </div>


                {/* DESCRIPTION */}

                <p className="mt-3 text-sm leading-6 text-slate-500 dark:text-slate-400">
                  {role.description}
                </p>


                {/* TOPICS */}

                <div className="mt-6 flex flex-wrap gap-2">

                  {role.topics.map((topic) => (

                    <span
                      key={topic}
                      className="rounded-md bg-slate-100 px-3 py-1.5 text-xs font-medium text-slate-600 dark:bg-slate-800 dark:text-slate-300"
                    >
                      {topic}
                    </span>

                  ))}

                </div>


                {/* ACTION */}

                <div className="mt-7 border-t border-slate-100 pt-5 dark:border-slate-800">

                  <span className="text-sm font-semibold text-indigo-600 dark:text-indigo-400">
                    Start preparation
                  </span>

                </div>

              </div>

            </button>

          ))}

        </div>


        {/* INFO */}

        <div className="mt-8 rounded-xl border border-slate-200 bg-white p-5 dark:border-slate-800 dark:bg-slate-900">

          <div className="flex gap-4">

            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-sm font-semibold text-slate-600 dark:bg-slate-800 dark:text-slate-300">
              AI
            </div>

            <div>

              <h3 className="text-sm font-semibold">
                Personalized interview practice
              </h3>

              <p className="mt-1 text-sm leading-6 text-slate-500 dark:text-slate-400">
                Choose your role first. You can then select difficulty
                and interview type before starting your AI-generated interview.
              </p>

            </div>

          </div>

        </div>

      </div>

    </main>
  )
}

export default RoleCards