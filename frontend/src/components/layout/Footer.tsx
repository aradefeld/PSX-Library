import { Link } from "react-router-dom";

export default function Footer() {
    return (
        <footer className="relative px-6 md:px-16 lg:px-24 xl:px-32 mt-20 w-full text-slate-300 bg-black border-t border-blue-900/40 py-10">
            <div className="flex flex-col md:flex-row justify-between w-full gap-10 border-b border-blue-900/30 pb-6">
                <div className="md:max-w-114">
                    <Link to="/" className="flex items-center gap-2.5 mb-4">
                        <img src="/faviconx.png" alt="PSX Library" className="w-9 h-9 object-contain opacity-90" />
                        <span className="text-2xl font-bold bg-gradient-to-r from-blue-400 to-green-500 bg-clip-text text-transparent">
                            PSX Library
                        </span>
                    </Link>
                    <p className="mt-4 text-slate-400 text-sm">
                        Discover, organize, and manage your Xbox game collection all in one place.
                        Track your achievements, view game details, and explore your gaming history.
                    </p>
                </div>
                <div className="flex-1 flex items-start md:justify-end gap-20">
                    <div>
                        <h2 className="font-semibold mb-5 text-blue-400">Navigation</h2>
                        <ul className="space-y-2">
                            <li>
                                <Link to="/dashboard" className="hover:text-blue-300 transition">Dashboard</Link>
                            </li>
                            <li>
                                <Link to="/game-clips" className="hover:text-blue-300 transition">Game Clips</Link>
                            </li>
                        </ul>
                    </div>
                    <div>
                        <h2 className="font-semibold mb-5 text-blue-400">About</h2>
                        <div className="space-y-2 text-slate-400">
                            <p>PSX Library</p>
                            <p>Manage your game collection</p>
                        </div>
                    </div>
                </div>
            </div>
            <p className="pt-4 text-center pb-5 text-slate-500 text-sm">
                Copyright 2026 © PSX Library. All Rights Reserved.
            </p>
        </footer>
    );
}
