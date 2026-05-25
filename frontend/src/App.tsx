import LoginButton from './LoginButton';
import Profile from './Profile';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import LandingPage from './LandingPage';
import Dashboard from './Dashboard';
import Friends from './Friends';
import PsnCallback from './PsnCallback';
import { useLocation } from 'react-router-dom'; // Import useLocation

function App() {
  const location = useLocation();
  const isOnProfilePage = location.pathname === '/profile'; 

  return (
    <>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/dashboard" element={<Dashboard />} />
        <Route path="/friends" element={<Friends />} />
        <Route path="/psn-callback" element={<PsnCallback />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </>
  );
}

export default App;