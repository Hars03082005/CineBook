import { Link, useNavigate } from 'react-router-dom';

export default function Navbar({ theme = 'user' }) {
  const navigate = useNavigate();
  const signedIn = Boolean(localStorage.getItem('token'));
  const isAdmin = theme === 'admin' || localStorage.getItem('role') === 'ADMIN';

  const logout = () => {
    ['token', 'role', 'userId', 'userName'].forEach(key => localStorage.removeItem(key));
    navigate('/');
  };

  return (
    <header className="cinema-header">
      <Link className="cinema-logo" to="/">Cine<span>Book</span></Link>
      <nav aria-label="Main navigation">
        <Link to="/movies">Now showing</Link>
        {isAdmin && <Link to="/admin">Dashboard</Link>}
        {signedIn ? <>
          {!isAdmin && <Link to="/my-bookings">My bookings</Link>}
          <Link to="/profile">Profile</Link>
          <button className="cinema-nav-button" onClick={logout}>Sign out</button>
        </> : <Link to="/user-login">Sign in</Link>}
      </nav>
    </header>
  );
}
