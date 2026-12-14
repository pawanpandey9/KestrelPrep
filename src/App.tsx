import { BrowserRouter, Routes, Route } from 'react-router-dom'

import Login from './pages/Login'
import Signup from './pages/Signup'
import ForgotPassword from './pages/ForgotPassword'
import ResetPassword from './pages/ResetPassword'
import Dashboard from './pages/Dashboard'
import Profile from './pages/Profile'
import CandidateProfile from './pages/CandidateProfile'
import InterviewSetup from './pages/InterviewSetup'
import Interview from './pages/Interview'

import AdminQuestionBank from './pages/AdminQuestionBank'
import Navbar from './components/Navbar'
import SidebarLayout from './components/SidebarLayout'
import Hero from './components/Hero'
import RoleCards from './components/RoleCards'
import ProtectedRoute from './components/ProtectedRoute'

function Home() {
  return (
    <>
      <Navbar />
      <Hero />
    </>
  )
}

function Roles() {
  return (
    <SidebarLayout>
      <RoleCards />
    </SidebarLayout>
  )
}

function App() {
  return (
    <BrowserRouter>
      <div className="min-h-screen bg-slate-50 transition-colors dark:bg-slate-950">

        <Routes>

          {/* PUBLIC ROUTES */}

          <Route path="/" element={<Home />} />

          <Route path="/login" element={<Login />} />

          <Route path="/signup" element={<Signup />} />

          <Route path="/forgot-password" element={<ForgotPassword />} />

          <Route path="/reset-password" element={<ResetPassword />} />

          <Route path="/candidates/:identifier" element={<CandidateProfile />} />


          {/* PROTECTED ROUTES */}

          <Route
            path="/dashboard"
            element={
              <ProtectedRoute>
                <Dashboard />
              </ProtectedRoute>
            }
          />

          <Route
            path="/profile"
            element={
              <ProtectedRoute>
                <Profile />
              </ProtectedRoute>
            }
          />

          <Route
            path="/roles"
            element={
              <ProtectedRoute>
                <Roles />
              </ProtectedRoute>
            }
          />

          <Route
            path="/setup"
            element={
              <ProtectedRoute>
                <InterviewSetup />
              </ProtectedRoute>
            }
          />

          <Route
            path="/admin/questions"
            element={
              <ProtectedRoute>
                <AdminQuestionBank />
              </ProtectedRoute>
            }
          />

          <Route
            path="/interview"
            element={
              <ProtectedRoute>
                <Interview />
              </ProtectedRoute>
            }
          />

        </Routes>

      </div>
    </BrowserRouter>
  )
}

export default App