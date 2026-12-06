import { useState } from 'react';
import { useAuth } from '../auth.jsx';
import { ErrorBox, Icon, Logo } from '../ui.jsx';

const COMPTES = [
  ['patient1', 'patient'],
  ['medecin', 'médecin'],
  ['admin', 'administrateur'],
];

export default function Login() {
  const { login } = useAuth();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(username.trim(), password);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="login-page">
      <section className="login-hero" aria-hidden="false">
        <Logo light size={42} />
        <div>
          <h2>Le pouls de la santé connectée.</h2>
          <p>
            Nabd surveille les constantes vitales à distance, détecte une urgence en quelques secondes,
            envoie les secours et prépare le dossier du médecin, même quand un service tombe en panne.
          </p>
          <ul className="login-points">
            <li><Icon name="activity" />Score d'alerte NEWS2 calculé en continu</li>
            <li><Icon name="truck" />Ambulance la plus proche envoyée automatiquement</li>
            <li><Icon name="shield" />Accès par rôle, droits d'assurance vérifiés</li>
          </ul>
        </div>
        <svg className="ecg" viewBox="0 0 1200 130" preserveAspectRatio="none" aria-hidden="true">
          <path d="M0 70h260l30-50 40 100 38-72 24 22h200l30-48 40 96 38-70 24 22h476" fill="none" stroke="#fff" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
        <span className="login-foot">Projet SOC · SOAP, REST, GraphQL, gRPC</span>
      </section>

      <section className="login-side">
        <form className="login" onSubmit={submit}>
          <span className="login-logo-mobile"><Logo /></span>
          <div>
            <h1>Bon retour</h1>
            <p className="muted">Connectez-vous à votre espace Nabd.</p>
          </div>
          <label>Identifiant
            <input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" required autoFocus placeholder="ex. medecin" />
          </label>
          <label>Mot de passe
            <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" required placeholder="••••••••" />
          </label>
          <ErrorBox error={error} />
          <button className="btn" disabled={busy}>{busy ? 'Connexion…' : 'Se connecter'}{!busy && <Icon name="arrow" size={18} />}</button>
          <div className="hint">
            <b>Comptes de démonstration :</b>{' '}
            {COMPTES.map(([c, r], i) => (
              <span key={c}>{i > 0 && ' · '}<code>{c}</code> ({r})</span>
            ))}
            {' '}et <code>patient2</code>. Mot de passe : variable <code>DEMO_PASSWORD</code> du fichier <code>.env</code>.
          </div>
        </form>
      </section>
    </div>
  );
}
