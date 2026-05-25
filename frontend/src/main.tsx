import React from "react";
import ReactDOM from "react-dom/client";
import { BrowserRouter as Router, Routes, Route, Navigate } from "react-router-dom";
import LandingPage from "./LandingPage";
import Dashboard from "./Dashboard";
import MicrosoftCallback from "./MicrosoftCallback";
import "./index.css";
import FriendLibrary from "./FriendLibrary";
import SteamCallback from "./SteamCallback";

const rootElement = document.getElementById("root");
if (!rootElement) {
  throw new Error("Root element not found");
}

ReactDOM.createRoot(rootElement).render(
  <React.StrictMode>
    <Router>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/dashboard" element={<Dashboard />} />
        <Route path="/library/:friendXuid" element={<FriendLibrary />} />
        <Route path="/microsoft-callback" element={<MicrosoftCallback />} />
        <Route path="/steam/callback" element={<SteamCallback />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Router>
  </React.StrictMode>
);