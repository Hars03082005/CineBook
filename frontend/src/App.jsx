import { BrowserRouter, Routes, Route } from 'react-router-dom';
import ProtectedRoute from './components/ProtectedRoute';

import LandingPage    from './pages/LandingPage';
import UserLogin      from './pages/UserLogin';
import UserRegister   from './pages/UserRegister';
import AdminLogin     from './pages/AdminLogin';
import ProfilePage from './pages/ProfilePage';
import ShowSelection  from './pages/ShowSelection';
import SeatSelection  from './pages/SeatSelection';
import PaymentPage    from './pages/PaymentPage';
import BookingHistory from './pages/BookingHistory';
import AdminDashboard from './pages/AdminDashboard';
import TicketPage     from './pages/TicketPage';

function App() {
  return (
    <BrowserRouter>
      <Routes>
        {/* Public */}
        <Route path="/"              element={<LandingPage />} />
        <Route path="/user-login"    element={<UserLogin />} />
        <Route path="/user-register" element={<UserRegister />} />
        <Route path="/admin-login"   element={<AdminLogin />} />

        {/* User */}
        <Route path="/movies"                     element={<LandingPage />} />
        <Route path="/movies/:movieId/shows"      element={<ShowSelection />} />
        <Route path="/shows/:showId/seats"         element={<ProtectedRoute><SeatSelection /></ProtectedRoute>} />
        <Route path="/payment/:bookingId"          element={<ProtectedRoute><PaymentPage /></ProtectedRoute>} />
        <Route path="/ticket/:ticketId"            element={<ProtectedRoute><TicketPage /></ProtectedRoute>} />
        <Route path="/my-bookings"                 element={<ProtectedRoute><BookingHistory /></ProtectedRoute>} />

        <Route path="/profile" element={<ProtectedRoute><ProfilePage /></ProtectedRoute>} />

        {/* Admin */}
        <Route path="/admin" element={<ProtectedRoute requiredRole="ADMIN"><AdminDashboard /></ProtectedRoute>} />

        {/* 404 */}
        <Route path="*" element={
          <div style={{ minHeight:'100vh', background:'#111010', display:'flex',
            alignItems:'center', justifyContent:'center', flexDirection:'column',
            fontFamily:"'Segoe UI',sans-serif", color:'#a99e97' }}>
            <div style={{ fontSize:'80px', marginBottom:'16px' }}>🎭</div>
            <h1 style={{ color:'#fff', marginBottom:'16px' }}>404 — Page Not Found</h1>
            <a href="/" style={{ color:'#efa75c', textDecoration:'none', padding:'10px 24px',
              border:'1px solid #efa75c44', borderRadius:'10px' }}>← Back to Home</a>
          </div>
        }/>
      </Routes>
    </BrowserRouter>
  );
}

export default App;
