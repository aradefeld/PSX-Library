import React, { useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import AuthLoadingScreen from './components/layout/AuthLoadingScreen';

const MicrosoftCallback: React.FC = () => {
    const navigate = useNavigate();
    const isProcessingRef = useRef(false);

    useEffect(() => {
        const handleRedirect = async () => {
            if (isProcessingRef.current) {
                return;
            }
            isProcessingRef.current = true;

            const urlParams = new URLSearchParams(window.location.search);
            const fragmentParams = new URLSearchParams(window.location.hash.substring(1));

            const code = urlParams.get('code');
            const idToken = fragmentParams.get('id_token');

            if (code || idToken) {
                try {
                    const response = await fetch('/api/xbox/callback', {
                        method: 'POST',
                        headers: {
                            'Content-Type': 'application/json',
                        },
                        body: JSON.stringify({ code, idToken }),
                    });

                    if (response.ok) {
                        const data = await response.json();
                        const loc = response.headers.get('Location');
                        if (loc) {
                            window.location.href = loc;
                        } else {
                            navigate('/dashboard?status=xbox_auth_success');
                        }
                    } else {
                        const errorData = await response.json();
                        navigate(`/dashboard?error=xbox_auth_failed&message=${errorData.error || response.statusText}`);
                    }
                } catch (error) {
                    // This is the catch block - error is now in scope
                    console.error('Error sending code/id_token to backend:', error);
                    navigate(`/dashboard?error=network_error&message=${(error as Error).message}`);
                }
            } else {
                // Handle error or missing parameters
                const error = urlParams.get('error') || fragmentParams.get('error');
                const errorDescription = urlParams.get('error_description') || fragmentParams.get('error_description');
                navigate(`/dashboard?error=${error || 'missing_params'}&message=${errorDescription || 'Code or ID Token missing'}`);
            }
        };

        handleRedirect();
    }, [navigate]);

    return <AuthLoadingScreen message="Processing Microsoft authentication" />;
};

export default MicrosoftCallback;