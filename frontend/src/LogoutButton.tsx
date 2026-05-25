// This component is currently a placeholder as Auth0 has been removed.
// Implement custom logout logic here if needed.
const LogoutButton = () => {
  const handleLogout = () => {
    localStorage.removeItem("xsts_token");
    localStorage.removeItem("xuid");
    localStorage.removeItem("uhs");
    localStorage.clear();
    sessionStorage.clear();
    window.location.href = "/"; // send user back to the landing page
  };

  return (
    <button 
      onClick={handleLogout} 
      className="px-6 py-2 border border-green-500 hover:bg-green-500/10 transition text-green-500 rounded-md font-medium"
    >
      Log Out
    </button>
  );
};

export default LogoutButton;