import { MenuIcon, XIcon } from "lucide-react";
import { useEffect, useState } from "react";
import { Link, useLocation } from "react-router-dom";
import LoginButton from "../../LoginButton";
import LogoutButton from "../../LogoutButton";

export default function Navbar() {
    const [openMobileMenu, setOpenMobileMenu] = useState(false);
    const [isAuthenticated, setIsAuthenticated] = useState(false);
    const location = useLocation();

    useEffect(() => {
        if (openMobileMenu) {
            document.body.classList.add("max-md:overflow-hidden");
        } else {
            document.body.classList.remove("max-md:overflow-hidden");
        }
    }, [openMobileMenu]);

    useEffect(() => {
        const checkAuth = () => {
            const params = new URLSearchParams(location.search);
            const xstsToken = params.get('xsts_token');
            const xuid = params.get('xuid');
            const uhs = params.get('uhs');

            if (xstsToken && xuid && uhs) {
                localStorage.setItem('xsts_token', xstsToken);
                localStorage.setItem('xuid', xuid);
                localStorage.setItem('uhs', uhs);
                setIsAuthenticated(true);
            } else {
                const storedToken = localStorage.getItem('xsts_token');
                const storedXuid = localStorage.getItem('xuid');
                const storedUhs = localStorage.getItem('uhs');
                setIsAuthenticated(!!(storedToken && storedXuid && storedUhs));
            }
        };
        checkAuth();
    }, [location.search]);

    const isActive = (path: string) => location.pathname === path;

    return (
        <nav className={`flex items-center fixed z-50 top-0 w-full px-6 md:px-16 lg:px-24 xl:px-32 py-4 border-b border-blue-900/40 ${openMobileMenu ? '' : 'backdrop-blur bg-black/60'}`}>
            {/* Logo */}
            <Link to="/dashboard" className="flex items-center gap-2.5 shrink-0">
                <img src="/faviconx.png" alt="PSX Library" className="w-10 h-10 object-contain" />
                <span className="text-2xl font-bold bg-gradient-to-r from-blue-400 to-green-500 bg-clip-text text-transparent">
                    PSX Library
                </span>
            </Link>

            {/* Desktop nav links */}
            {isAuthenticated && (
                <div className="hidden items-center gap-8 md:flex absolute left-1/2 transform -translate-x-1/2">
                    <Link
                        to="/dashboard"
                        className={`text-slate-300 hover:text-blue-300 transition-colors ${isActive('/dashboard') ? 'border-b-2 border-blue-400 pb-1 text-blue-300' : ''}`}
                    >
                        Dashboard
                    </Link>
                </div>
            )}

            {/* Desktop right side */}
            <div className="flex items-center gap-4 ml-auto">
                {isAuthenticated ? (
                    <div className="hidden md:block">
                        <LogoutButton />
                    </div>
                ) : (
                    <div className="hidden md:block">
                        <LoginButton />
                    </div>
                )}
                <button onClick={() => setOpenMobileMenu(!openMobileMenu)} className="md:hidden text-slate-300">
                    <MenuIcon size={26} className="active:scale-90 transition" />
                </button>
            </div>

            {/* Mobile menu */}
            <div className={`fixed inset-0 flex flex-col items-center justify-center gap-6 text-lg font-medium bg-black/80 backdrop-blur-md md:hidden transition duration-300 ${openMobileMenu ? "translate-x-0" : "-translate-x-full"}`}>
                <img src="/faviconx.png" alt="PSX Library" className="w-16 h-16 object-contain mb-2 opacity-90" />
                {isAuthenticated && (
                    <>
                        <Link
                            to="/dashboard"
                            onClick={() => setOpenMobileMenu(false)}
                            className={`nav-link ${isActive('/dashboard') ? 'border-b-2 border-blue-400 pb-1 text-blue-300' : ''}`}
                        >
                            Dashboard
                        </Link>
                    </>
                )}
                {isAuthenticated ? (
                    <LogoutButton />
                ) : (
                    <LoginButton />
                )}
                <button
                    className="aspect-square size-10 p-1 items-center justify-center bg-blue-700 hover:bg-blue-800 transition text-white rounded-md flex"
                    onClick={() => setOpenMobileMenu(false)}
                >
                    <XIcon />
                </button>
            </div>
        </nav>
    );
}
