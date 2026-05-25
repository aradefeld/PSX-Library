import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { callSteamCallback } from './services/backend';
import AuthLoadingScreen from './components/layout/AuthLoadingScreen';

const SteamCallback = () => {
    const location = useLocation();
    const navigate = useNavigate();
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        const handleCallback = async () => {
            try {
                const data = await callSteamCallback(location.search);
                if (data.steamId) {
                    localStorage.setItem('steam_id', data.steamId);
                    navigate('/dashboard');
                } else {
                    setError('Failed to extract Steam ID from login response.');
                }
            } catch (err: any) {
                console.error('Steam login failed', err);
                setError(err.message || 'Steam login failed. Please try again.');
            } finally {
                setLoading(false);
            }
        };

        handleCallback();
    }, [location.search, navigate]);

    if (loading) return <AuthLoadingScreen message="Verifying Steam login" />;

    return (
        <div className="flex flex-col items-center justify-center min-h-screen bg-black text-white p-4">
            {error ? (
                <div className="flex flex-col items-center gap-4 text-center max-w-md">
                    <p className="text-xl font-bold text-red-500">Login Failed</p>
                    <p className="text-slate-400">{error}</p>
                    <button
                        onClick={() => navigate('/')}
                        className="mt-4 px-6 py-2 bg-green-600 hover:bg-green-700 transition text-white rounded-md"
                    >
                        Go back to home
                    </button>
                </div>
            ) : (
                <p className="text-slate-400">Redirecting...</p>
            )}
        </div>
    );
};

export default SteamCallback;
