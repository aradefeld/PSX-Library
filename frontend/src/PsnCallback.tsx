import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { linkPsnAccount } from './services/backend';

const PsnCallback = () => {
    const [searchParams] = useSearchParams();
    const navigate = useNavigate();
    const [status, setStatus] = useState<'loading' | 'success' | 'error'>('loading');
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        const linkPayload = async () => {
            const code = searchParams.get('code');
            const xuid = localStorage.getItem('xuid'); // Assuming xuid is stored in localStorage

            if (!code) {
                setStatus('error');
                setError('No authorization code found in URL.');
                return;
            }

            if (!xuid) {
                setStatus('error');
                setError('User session not found. Please log in again.');
                return;
            }

            try {
                await linkPsnAccount(xuid, code);
                setStatus('success');
                // Redirect back to dashboard after a short delay
                setTimeout(() => {
                    navigate('/dashboard');
                }, 2000);
            } catch (err: any) {
                setStatus('error');
                setError(err.message || 'Failed to link PSN account.');
            }
        };

        linkPayload();
    }, [searchParams, navigate]);

    return (
        <div className="min-h-screen bg-black flex items-center justify-center p-6 text-center">
            <div className="max-w-md w-full bg-slate-900 border border-green-500/20 rounded-2xl p-8 shadow-2xl">
                {status === 'loading' && (
                    <div className="space-y-4">
                        <div className="w-12 h-12 border-4 border-green-500 border-t-transparent rounded-full animate-spin mx-auto"></div>
                        <h2 className="text-xl font-bold text-white">Linking PlayStation Account...</h2>
                        <p className="text-slate-400">Talking to Sony servers, please wait.</p>
                    </div>
                )}

                {status === 'success' && (
                    <div className="space-y-4">
                        <div className="w-12 h-12 bg-green-500 rounded-full flex items-center justify-center mx-auto">
                            <svg className="w-8 h-8 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={3} d="M5 13l4 4L19 7" />
                            </svg>
                        </div>
                        <h2 className="text-xl font-bold text-white">Success!</h2>
                        <p className="text-slate-400">Your PlayStation library is being synced. Redirecting you back...</p>
                    </div>
                )}

                {status === 'error' && (
                    <div className="space-y-4">
                        <div className="w-12 h-12 bg-red-500 rounded-full flex items-center justify-center mx-auto">
                            <span className="text-2xl text-white font-bold">!</span>
                        </div>
                        <h2 className="text-xl font-bold text-white">Link Failed</h2>
                        <p className="text-red-400">{error}</p>
                        <button 
                            onClick={() => navigate('/dashboard')}
                            className="mt-4 px-6 py-2 bg-slate-800 hover:bg-slate-700 text-white rounded-lg transition-colors"
                        >
                            Return to Dashboard
                        </button>
                    </div>
                )}
            </div>
        </div>
    );
};

export default PsnCallback;
