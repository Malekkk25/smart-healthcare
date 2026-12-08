import { useEffect, useState } from 'react';
import { Navigate, NavLink, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth.jsx';
import { Avatar, Icon, Logo } from './ui.jsx';
import Login from './pages/Login.jsx';
import Accueil from './pages/Accueil.jsx';
import RendezVous from './pages/RendezVous.jsx';
import Ordonnances from './pages/Ordonnances.jsx';
import Profil from './pages/Profil.jsx';
import Droits from './pages/Droits.jsx';
import Patients from './pages/Patients.jsx';
import FichePatient from './pages/FichePatient.jsx';
import Alertes from './pages/Alertes.jsx';
import Creneaux from './pages/Creneaux.jsx';
import Ambulances from './pages/Ambulances.jsx';
import Interventions from './pages/Interventions.jsx';
import Carte from './pages/Carte.jsx';
import Agenda from './pages/Agenda.jsx';
import Statistiques from './pages/Statistiques.jsx';

// [chemin, libellé, icône] ; un libellé de groupe est une chaîne seule
const NAV = {
  PATIENT: [
    ['/accueil', 'Accueil', 'home'],
    'Mon suivi',
    ['/rendez-vous', 'Mes rendez-vous', 'calendar'],
    ['/prescriptions', 'Mes ordonnances', 'pill'],
    ['/droits', 'Mes droits CNAM', 'shield'],
    ['/profil', 'Mon profil', 'user'],
  ],
  MEDECIN: [
    ['/accueil', 'Tableau de bord', 'home'],
    'Surveillance',
    ['/agenda', 'Mon agenda', 'calendar'],
    ['/alertes', 'Alertes en direct', 'bell'],
    ['/statistiques', 'Statistiques', 'chart'],
    ['/interventions', 'Interventions', 'activity'],
    ['/carte', 'Carte des secours', 'map'],
    'Patientèle',
    ['/patients', 'Patients', 'users'],
    ['/droits', 'Droits CNAM', 'shield'],
  ],
  ADMIN: [
    ['/accueil', 'Tableau de bord', 'home'],
    'Opérations',
    ['/statistiques', 'Statistiques', 'chart'],
    ['/interventions', 'Interventions', 'activity'],
    ['/carte', 'Carte des secours', 'map'],
    ['/emergency/ambulances', 'Ambulances et urgences', 'truck'],
    ['/creneaux', 'Créneaux', 'clock'],
    'Patientèle',
    ['/patients', 'Patients', 'users'],
    ['/droits', 'Droits CNAM', 'shield'],
  ],
};

const ROLE_LABEL = { PATIENT: 'patient', MEDECIN: 'médecin', ADMIN: 'administrateur' };
const HOME = '/accueil';

function Layout() {
  const { session, logout } = useAuth();
  const [ouvert, setOuvert] = useState(false);
  const { pathname } = useLocation();
  useEffect(() => { setOuvert(false); }, [pathname]);

  return (
    <div className={`app ${ouvert ? 'menu-open' : ''}`}>
      <aside className="sidebar" aria-label="Navigation principale">
        <Logo light />
        <nav className="nav">
          {NAV[session.role].map((item) => (typeof item === 'string'
            ? <span key={item} className="nav-label">{item}</span>
            : (
              <NavLink key={item[0]} to={item[0]} className={({ isActive }) => (isActive ? 'active' : '')}>
                <Icon name={item[2]} />{item[1]}
              </NavLink>
            )))}
        </nav>
        <div className="side-user">
          <Avatar name={session.user} />
          <div className="who"><strong>{session.user}</strong><span>{ROLE_LABEL[session.role]}</span></div>
          <button className="icon-btn" onClick={logout} title="Se déconnecter" aria-label="Se déconnecter"><Icon name="logout" size={18} /></button>
        </div>
      </aside>
      {ouvert && <div className="scrim" onClick={() => setOuvert(false)} />}

      <div className="main">
        <div className="mobilebar">
          <button className="icon-btn" onClick={() => setOuvert(true)} aria-label="Ouvrir le menu"><Icon name="menu" /></button>
          <Logo size={30} />
          <Avatar name={session.user} size={32} />
        </div>
        <main className="content"><Outlet /></main>
      </div>
    </div>
  );
}

/** Autorise l'accès seulement aux rôles listés. */
function Protected({ roles, children }) {
  const { session } = useAuth();
  if (!session) return <Navigate to="/connexion" replace />;
  if (roles && !roles.includes(session.role)) return <Navigate to={HOME} replace />;
  return children;
}

export default function App() {
  const { session } = useAuth();
  const staff = ['MEDECIN', 'ADMIN'];
  return (
    <Routes>
      <Route path="/connexion" element={session ? <Navigate to={HOME} replace /> : <Login />} />
      <Route element={<Protected><Layout /></Protected>}>
        <Route path="/" element={<Navigate to={HOME} replace />} />
        <Route path="/accueil" element={<Accueil />} />
        <Route path="/rendez-vous" element={<Protected roles={['PATIENT']}><RendezVous /></Protected>} />
        <Route path="/prescriptions" element={<Protected roles={['PATIENT']}><Ordonnances /></Protected>} />
        <Route path="/profil" element={<Protected roles={['PATIENT']}><Profil /></Protected>} />
        <Route path="/droits" element={<Droits />} />
        <Route path="/patients" element={<Protected roles={staff}><Patients /></Protected>} />
        <Route path="/patients/:id" element={<Protected roles={staff}><FichePatient /></Protected>} />
        <Route path="/agenda" element={<Protected roles={['MEDECIN']}><Agenda /></Protected>} />
        <Route path="/alertes" element={<Protected roles={['MEDECIN']}><Alertes /></Protected>} />
        <Route path="/emergency/ambulances" element={<Protected roles={['ADMIN']}><Ambulances /></Protected>} />
        <Route path="/creneaux" element={<Protected roles={['ADMIN']}><Creneaux /></Protected>} />
        <Route path="/statistiques" element={<Protected roles={staff}><Statistiques /></Protected>} />
        <Route path="/interventions" element={<Protected roles={staff}><Interventions /></Protected>} />
        <Route path="/carte" element={<Protected roles={staff}><Carte /></Protected>} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
