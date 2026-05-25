import React from 'react';

const LoginButton: React.FC = () => {
  const handleLogin = () => {
    console.log("Login clicked");
    // Generate a random state for CSRF protection
    const state = Math.random().toString(36).substring(2, 15) + Math.random().toString(36).substring(2, 15);

    // Microsoft Identity Platform v2.0 authorization endpoint
    const microsoftAuthUrl = new URL('https://login.microsoftonline.com/common/oauth2/v2.0/authorize');
    microsoftAuthUrl.searchParams.append('client_id', '1a36fbe8-97d8-4f86-8115-d6ea9237569f');
    microsoftAuthUrl.searchParams.append('response_type', 'code');
    microsoftAuthUrl.searchParams.append('redirect_uri', 'http://localhost:5173/microsoft-callback');
    microsoftAuthUrl.searchParams.append('response_mode', 'query');
    microsoftAuthUrl.searchParams.append('scope', 'openid profile offline_access XboxLive.signin XboxLive.offline_access');
    microsoftAuthUrl.searchParams.append('state', state);

    const finalUrl = microsoftAuthUrl.toString();
    console.log("Redirecting to:", finalUrl);
    
    // Use window.location.replace instead of href to prevent back button issues
    window.location.replace(finalUrl);
  };

  return (
    <button 
      onClick={handleLogin} 
      className="px-6 py-2 bg-green-600 hover:bg-green-700 transition text-white rounded-md font-medium"
    >
      Log In
    </button>
  );
};

export default LoginButton;