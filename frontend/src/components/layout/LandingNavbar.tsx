import { useAuth0 } from "@auth0/auth0-react";
import LoginButton from "../../LoginButton";

export default function LandingNavbar() {
    const { isAuthenticated } = useAuth0();

    return (
        <nav className="flex items-center justify-between fixed z-50 top-0 w-full px-6 md:px-16 lg:px-24 xl:px-32 py-4 backdrop-blur bg-black/60 border-b border-blue-900/40">
            <div className="flex items-center gap-2.5">
                <img src="/faviconx.png" alt="PSX Library" className="w-10 h-10 object-contain" />
                <span className="text-2xl font-bold bg-gradient-to-r from-blue-400 to-green-500 bg-clip-text text-transparent">PSX Library</span>
            </div>
            <div className="flex items-center gap-4">
                {!isAuthenticated && <LoginButton />}
            </div>
        </nav>
    );
}