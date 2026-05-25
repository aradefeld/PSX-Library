import { useEffect, useState } from "react";
import { useLocation } from "react-router-dom"; // Import useLocation to access URL query parameters
import { callBackend, callProfile } from "./services/backend"; // Import the backend services

const Profile = () => {
  const location = useLocation();
  const [xstsToken, setXstsToken] = useState<string | undefined>(undefined);
  const [xuid, setXuid] = useState<string | undefined>(undefined);
  const [uhs, setUhs] = useState<string | undefined>(undefined);
  const [profileData, setProfileData] = useState<any | null>(null);
  const [backendResponse, setBackendResponse] = useState<any | null>(null);
  const [backendError, setBackendError] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true); // Add a loading state

  useEffect(() => {
    const queryParams = new URLSearchParams(location.search);
    const token = queryParams.get('xsts_token');
    const xuidParam = queryParams.get('xuid');
    const uhsParam = queryParams.get('uhs');
    const error = queryParams.get('error');
    const errorMessage = queryParams.get('message');

    if (token && xuidParam && uhsParam) {
      setXstsToken(token);
      setXuid(xuidParam);
      setUhs(uhsParam);

      // Fetch profile automatically on login
      fetchProfile(token, xuidParam, uhsParam);
    } else if (error) {
      setBackendError(`Authentication failed: ${errorMessage || error}`);
      setIsLoading(false);
    } else {
      setBackendError("No session data found. Please log in first.");
      setIsLoading(false);
    }
  }, [location.search]);

  const fetchProfile = async (token: string, xuidVal: string, uhsVal: string) => {
    try {
      const data = await callProfile(token, xuidVal, uhsVal);
      setProfileData(data);
    } catch (error: any) {
      setBackendError("Failed to fetch profile: " + error.message);
    } finally {
      setIsLoading(false);
    }
  };

  const handleCallBackend = async () => {
    if (!xstsToken || !xuid || !uhs) {
      setBackendError("Required session data (token, XUID, or UHS) missing. Please log in.");
      return;
    }
    setBackendError(null);
    try {
      const response = await callBackend(xstsToken, xuid, uhs);
      setBackendResponse(response);
    } catch (error: any) {
      setBackendError(error.message || "Failed to call backend.");
    }
  };

  if (isLoading) {
    return <div className="loading-text">Loading profile data...</div>;
  }

  // Helper to find specific setting value
  const getSetting = (settings: any[], name: string) => {
    return settings?.find(s => s.id === name)?.value;
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '1rem', padding: '2rem' }}>
      {xstsToken ? (
        <>
          <div style={{ textAlign: 'center', color: '#f7fafc', display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '1rem' }}>
            {profileData && (
              <>
                <img
                  src={getSetting(profileData.profileUsers[0].settings, "GameDisplayPicRaw")}
                  alt="Gamerpic"
                  style={{ width: '100px', height: '100px', borderRadius: '50%', border: '3px solid #107c10' }}
                />
                <div style={{ fontSize: '1.8rem', fontWeight: 'bold' }}>
                  Welcome, {getSetting(profileData.profileUsers[0].settings, "Gamertag")}!
                </div>
              </>
            )}
            <div style={{ color: '#a0aec0' }}>Successfully authenticated with Xbox Live!</div>
          </div>

          <button
            onClick={handleCallBackend}
            className="button login"
            style={{ marginTop: '1rem' }}
          >
            Fetch Title History (Playtime)
          </button>
        </>
      ) : (
        <div style={{ color: '#fc8181', fontSize: '1.5rem', textAlign: 'center' }}>
          Authentication Required. Please log in.
        </div>
      )}

      {backendError && (
        <div style={{ color: '#fc8181', marginTop: '1rem', textAlign: 'center' }}>
          Error: {backendError}
        </div>
      )}

      {backendResponse && (
        <div style={{ marginTop: '2rem', width: '90%', maxWidth: '800px' }}>
          <h3 style={{ fontSize: '1.8rem', color: '#f7fafc', marginBottom: '1.5rem', textAlign: 'center' }}>Title History</h3>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
            {backendResponse.titles
            
            ?.filter((title: any) => {
              const raw = title.titleHistory?.minutesPlayed ?? "0";
              const minutes = parseInt(raw, 10);
              return minutes > 0; // keep only games with > 0 minutes
            })
            ?.map((title: any) => (
              <div key={title.titleId} style={{
                backgroundColor: '#2d313c',
                borderRadius: '8px',
                padding: '1rem',
                display: 'flex',
                alignItems: 'center',
                gap: '1.5rem',
                boxShadow: '0 4px 6px rgba(0,0,0,0.1)'
              }}>
                <img
                  src={title.images?.find((img: any) => img.type === "BoxArt" || img.type === "Poster")?.url || title.displayInfo?.imageIcon || 'https://placehold.co/64'}
                  alt={title.name}
                  style={{ width: '64px', height: '64px', borderRadius: '4px', objectFit: 'cover' }}
                />
                <div style={{ flex: 1 }}>
                  <div style={{ fontSize: '1.2rem', fontWeight: 'bold', color: '#f7fafc' }}>{title.name}</div>
                  <div style={{ color: '#a0aec0', fontSize: '0.9rem' }}>
                    Played on: {title.titleHistory?.lastTimePlayed ? new Date(title.titleHistory.lastTimePlayed).toLocaleDateString() : 'Unknown'}
                  </div>
                </div>
                <div style={{ textAlign: 'right' }}>
                  <div style={{ fontSize: '1.1rem', color: '#107c10', fontWeight: 'bold' }}>
                    {title.titleHistory?.minutesPlayed && title.titleHistory.minutesPlayed !== "0"
                      ? (parseInt(title.titleHistory.minutesPlayed) >= 60
                        ? `${Math.round(parseInt(title.titleHistory.minutesPlayed) / 60)} hrs`
                        : `${title.titleHistory.minutesPlayed} mins`)
                      : `${title.titleHistory?.minutesPlayed || 0} mins`}
                  </div>
                  <div style={{ color: '#718096', fontSize: '0.8rem' }}>Playtime</div>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};

export default Profile;