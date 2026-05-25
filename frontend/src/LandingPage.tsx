// Remove the useAuth0 import and usage
import { useEffect } from 'react';
// Remove: import { useAuth0 } from '@auth0/auth0-react';
import { useNavigate } from 'react-router-dom';
import LoginButton from './LoginButton';
import LandingNavbar from './components/layout/LandingNavbar';
import Footer from './components/layout/Footer';
import LenisScroll from './components/layout/LenisScroll';
import SectionTitle from './components/layout/SectionTitle';
import { featuresData } from './components/layout/featuresData';

const LandingPage = () => {
    // Remove Auth0 hooks
    // const { isAuthenticated, isLoading } = useAuth0();
    const navigate = useNavigate();

    return (
        <>
            <LandingNavbar />
            <LenisScroll />
            <div className="flex flex-col items-center justify-center text-center px-4 green-hero-gradient bg-black bg-no-repeat bg-cover pt-20 pb-32 min-h-screen">
                {/* Favicon badge */}
                <div className="flex flex-col items-center gap-4 mb-8">
                    <img
                        src="/faviconx.png"
                        alt="PSX Library"
                        className="w-28 h-28 object-contain drop-shadow-[0_0_24px_rgba(59,130,246,0.5)]"
                        style={{ animation: 'logoPulse 3s ease-in-out infinite' }}
                    />
                    <div className="flex items-center gap-2 px-4 py-1.5 rounded-full border border-blue-500/30 bg-blue-950/30 backdrop-blur-sm">
                        <span className="text-sm font-medium text-blue-300 tracking-widest uppercase">PSX Library</span>
                    </div>
                    <style>{`
                        @keyframes logoPulse {
                            0%, 100% { transform: scale(1);    filter: drop-shadow(0 0 18px rgba(59,130,246,0.45)); }
                            50%      { transform: scale(1.05); filter: drop-shadow(0 0 32px rgba(59,130,246,0.75)); }
                        }
                    `}</style>
                </div>
                <h1 className="mt-2 text-5xl/15 md:text-[64px]/19 font-semibold max-w-2xl text-white">
                    Every gamer needs a{" "}
                    <span className="bg-gradient-to-r from-blue-400 via-green-400 to-green-500 bg-clip-text text-transparent">
                        library
                    </span>
                </h1>
                <p className="text-base text-slate-300 max-w-lg mt-2">
                    Discover, organize, and manage your Xbox game collection all in one place.
                    Track your achievements, view game details, and explore your gaming history.
                </p>
                <div className="flex items-center gap-4 mt-8">
                    <LoginButton />
                </div>
            </div>

            <div className="bg-black relative z-10 py-1">
                <SectionTitle 
                    text1="FEATURES" 
                    text2="Built for gamers" 
                    text3="Everything you need to manage and explore your Xbox game collection." 
                />

                <div className="flex flex-wrap items-center justify-center gap-6 md:gap-4 mt-10 px-6 md:px-16 lg:px-24 xl:px-32 pb-20">
                    {featuresData.map((feature, index) => {
                        const IconComponent = feature.icon;
                        return (
                            <div key={index} className="p-6 rounded-xl space-y-3 border border-green-500/20 bg-black/50 backdrop-blur-sm max-w-80 md:max-w-66">
                                <IconComponent className="text-green-500 size-8 mt-4" strokeWidth={1.3} />
                                <h3 className="text-base font-medium text-white">{feature.title}</h3>
                                <p className="text-slate-400">{feature.description}</p>
                            </div>
                        );
                    })}
                </div>
            </div>
            <div className="flex flex-col items-center text-center justify-center mt-20 mb-20 green-gradient-overlay py-20 max-w-7xl mx-auto rounded-xl border border-blue-500/20 bg-black/50 backdrop-blur-sm">
                <img src="/faviconx.png" alt="PSX Library" className="w-16 h-16 object-contain mb-4 opacity-90" />
                <h3 className="text-3xl font-semibold mt-4 mb-4 text-white">Ready to Get Started?</h3>
                <p className="text-slate-300 max-w-xl mx-auto">
                    Join thousands of gamers and organize your PSX Library today.
                </p>
                <div className="flex items-center gap-4 mt-8">
                    <LoginButton />
                </div>
            </div>

            <Footer />
        </>
    );
};

export default LandingPage;