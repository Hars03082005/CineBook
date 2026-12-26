import { Navigate, useLocation } from 'react-router-dom';

// ProtectedRoute — guards pages that require authentication
// OOAD: Demonstrates Single Responsibility Principle
const ProtectedRoute = ({ children, requiredRole }) => {
  const location = useLocation();
  const token = localStorage.getItem('token');
  const role = localStorage.getItem('role');

  if (!token) return <Navigate to={requiredRole === 'ADMIN' ? '/admin-login' : '/user-login'}
    state={{ returnTo: location.pathname }} replace />;
  if (requiredRole && role !== requiredRole) return <Navigate to="/" replace />;

  return children;
};

export default ProtectedRoute;
