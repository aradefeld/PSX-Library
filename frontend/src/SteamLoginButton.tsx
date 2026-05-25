import React from 'react';
import { callSteamLogin } from './services/backend';

const SteamLoginButton: React.FC = () => {
  return (
    <button
      onClick={callSteamLogin}
      className="px-5 py-2.5 bg-[#171a21] hover:bg-[#2a475e] transition-colors text-white rounded-md font-medium flex items-center gap-2.5 w-fit"
    >
      <img
        src="https://community.cloudflare.steamstatic.com/public/shared/images/header/logo_steam.svg?t=962016"
        alt="Steam"
        className="h-5"
      />
      Login with Steam
    </button>
  );
};

export default SteamLoginButton;
