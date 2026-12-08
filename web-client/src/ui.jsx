import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';

/** Charge des données ; relance quand deps change ou via reload(). */
export function useFetch(fn, deps = []) {
  const [state, setState] = useState({ data: null, error: null, loading: true });
  const run = useCallback(() => {
    setState((s) => ({ ...s, loading: true, error: null }));
    fn().then(
      (data) => setState({ data, error: null, loading: false }),
      (error) => setState({ data: null, error, loading: false }),
    );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  useEffect(() => { run(); }, [run]);
  return { ...state, reload: run };
}

// ------------------------------------------------------------------ identité visuelle

/** Icônes (tracés simples, style contour) : <Icon name="bell" /> hérite de la couleur du texte. */
const ICONS = {
  home: 'M3 11l9-8 9 8v9a2 2 0 0 1-2 2h-4v-7H9v7H5a2 2 0 0 1-2-2z',
  calendar: 'M7 3v3M17 3v3M4 8h16M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
  pill: 'M10.5 20.5l-7-7a4.95 4.95 0 0 1 7-7l7 7a4.95 4.95 0 0 1-7 7zM8.5 8.5l7 7',
  user: 'M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z',
  users: 'M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75',
  shield: 'M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10zM9 12l2 2 4-4',
  bell: 'M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.73 21a2 2 0 0 1-3.46 0',
  activity: 'M22 12h-4l-3 9L9 3l-3 9H2',
  map: 'M1 6v16l7-4 8 4 7-4V2l-7 4-8-4-7 4zM8 2v16M16 6v16',
  chart: 'M4 20V10M10 20V4M16 20v-7M22 20H2',
  truck: 'M1 3h15v13H1zM16 8h4l3 3v5h-7zM5.5 21a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5zM18.5 21a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z',
  clock: 'M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM12 6v6l4 2',
  logout: 'M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9',
  menu: 'M3 12h18M3 6h18M3 18h18',
  close: 'M18 6L6 18M6 6l12 12',
  heart: 'M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z',
  plus: 'M12 5v14M5 12h14',
  arrow: 'M5 12h14M12 5l7 7-7 7',
  warning: 'M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0zM12 9v4M12 17h.01',
  check: 'M20 6L9 17l-5-5',
  video: 'M23 7l-7 5 7 5V7zM3 5h11a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z',
};

export function Icon({ name, size = 20, className = '' }) {
  return (
    <svg className={`icon ${className}`} width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
         strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={ICONS[name] || ICONS.activity} />
    </svg>
  );
}

/** Logo Nabd : un tracé de pouls (électrocardiogramme) dans une pastille. */
export function Logo({ size = 36, withName = true, light = false }) {
  return (
    <span className={`logo ${light ? 'logo-light' : ''}`}>
      <svg width={size} height={size} viewBox="0 0 40 40" role="img" aria-label="Nabd">
        <defs>
          <linearGradient id="nabd-g" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#17b3a3" />
            <stop offset="1" stopColor="#0a6e8f" />
          </linearGradient>
        </defs>
        <rect width="40" height="40" rx="11" fill="url(#nabd-g)" />
        <path d="M5 21h8l3-8 5 16 4-11 2 3h8" fill="none" stroke="#fff" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
      {withName && <span className="logo-name">Nabd</span>}
    </span>
  );
}

export function Avatar({ name = '?', size = 36 }) {
  const initiales = String(name).split(/[\s._-]+/).filter(Boolean).slice(0, 2).map((s) => s[0].toUpperCase()).join('') || '?';
  return <span className="avatar" style={{ width: size, height: size, fontSize: size * 0.4 }}>{initiales}</span>;
}

// ------------------------------------------------------------------ messages et états

export function ErrorBox({ error }) {
  if (!error) return null;
  return (
    <div className="alert alert-error" role="alert">
      <Icon name="warning" size={18} />
      <div>
        <strong>{error.message}</strong>
        {error.correlationId && <div className="muted small">Code {error.code} · corrélation {error.correlationId}</div>}
      </div>
    </div>
  );
}

export function Loading({ children = 'Chargement…' }) {
  return <div className="loading"><span className="spinner" aria-hidden="true" />{children}</div>;
}

/** Bloc gris animé en attendant les données. */
export function Skeleton({ height = 16, width = '100%' }) {
  return <span className="skeleton" style={{ height, width }} />;
}

export function Empty({ icon = 'activity', title, children }) {
  return (
    <div className="empty">
      <span className="empty-icon"><Icon name={icon} size={26} /></span>
      <strong>{title}</strong>
      {children && <p className="muted">{children}</p>}
    </div>
  );
}

const TONES = {
  DISPONIBLE: 'ok', CONFIRME: 'ok', FAIBLE: 'ok',
  EN_INTERVENTION: 'warn', MOYEN: 'warn', ANNULE: 'muted', TERMINE: 'info',
  HORS_SERVICE: 'bad', ELEVE: 'bad',
  CRITIQUE: 'bad', ELEVEE: 'bad', MOYENNE: 'warn',
  COMPLETED: 'ok', SUCCEEDED: 'ok', DEGRADED: 'warn', RUNNING: 'info', FAILED: 'bad', PENDING: 'muted',
  OPEN: 'bad', ACKNOWLEDGED: 'warn', CLOSED: 'muted',
};
const LIBELLES = {
  COMPLETED: 'terminée', SUCCEEDED: 'réussie', DEGRADED: 'mode dégradé', FAILED: 'échec', RUNNING: 'en cours',
  PENDING: 'en attente', OPEN: 'ouverte', ACKNOWLEDGED: 'prise en compte', CLOSED: 'fermée',
  CONFIRME: 'confirmé', ANNULE: 'annulé', TERMINE: 'terminé', ELEVEE: 'élevée', ELEVE: 'élevé',
};

export function Badge({ value }) {
  const tone = TONES[value] || 'muted';
  return (
    <span className={`badge badge-${tone}`}>
      <i className="badge-dot" />{LIBELLES[value] || String(value).replaceAll('_', ' ').toLowerCase()}
    </span>
  );
}

// ------------------------------------------------------------------ mise en page

export function PageTitle({ title, subtitle, children }) {
  return (
    <header className="page-title">
      <div>
        <h1>{title}</h1>
        {subtitle && <p className="muted">{subtitle}</p>}
      </div>
      {children && <div className="page-actions">{children}</div>}
    </header>
  );
}

/** Tuile de chiffre clé. tone : ok | warn | bad | info (couleur de l'icône). */
export function Stat({ icon, label, value, hint, tone = 'info', to }) {
  const contenu = (
    <>
      <span className={`stat-icon tone-${tone}`}><Icon name={icon} size={22} /></span>
      <span className="stat-body">
        <span className="stat-label">{label}</span>
        <span className="stat-value">{value ?? '–'}</span>
        {hint && <span className="stat-hint">{hint}</span>}
      </span>
    </>
  );
  return to ? <Link className="stat stat-link" to={to}>{contenu}</Link> : <div className="stat">{contenu}</div>;
}

export function Pending({ title, owner = 'personne B', children }) {
  return (
    <div className="alert alert-info">
      <Icon name="activity" size={18} />
      <div><strong>{title}</strong><p>En attente de la livraison de {owner}. {children}</p></div>
    </div>
  );
}

// ------------------------------------------------------------------ constantes vitales

/** Couleur d'une constante selon des seuils inspirés de NEWS2 (indicatif, le score fait foi côté serveur). */
export function vitalTone(nom, v) {
  if (v == null) return 'muted';
  switch (nom) {
    case 'pouls': return v > 130 || v < 41 ? 'bad' : v > 110 || v < 51 ? 'warn' : 'ok';
    case 'fr': return v > 24 || v < 9 ? 'bad' : v > 20 || v < 12 ? 'warn' : 'ok';
    case 'spo2': return v <= 91 ? 'bad' : v <= 95 ? 'warn' : 'ok';
    case 'pas': return v <= 90 || v >= 220 ? 'bad' : v <= 110 ? 'warn' : 'ok';
    case 'temp': return v >= 39.1 || v <= 35 ? 'bad' : v > 38 || v <= 36 ? 'warn' : 'ok';
    default: return 'ok';
  }
}

/** Courbe compacte d'une série de valeurs (la plus ancienne à gauche). */
export function Sparkline({ values, width = 160, height = 44, tone = 'info' }) {
  const v = (values || []).filter((x) => x != null);
  if (v.length < 2) return <span className="muted small">pas assez de mesures</span>;
  const min = Math.min(...v);
  const max = Math.max(...v);
  const pas = width / (v.length - 1);
  const y = (x) => (max === min ? height / 2 : height - 4 - ((x - min) / (max - min)) * (height - 8));
  const points = v.map((x, i) => `${(i * pas).toFixed(1)},${y(x).toFixed(1)}`).join(' ');
  return (
    <svg className={`spark tone-${tone}`} width={width} height={height} viewBox={`0 0 ${width} ${height}`} aria-hidden="true">
      <polyline points={points} fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
      <circle cx={(v.length - 1) * pas} cy={y(v[v.length - 1])} r="3.2" fill="currentColor" />
    </svg>
  );
}

export const fmtDateTime = (iso) =>
  new Date(iso).toLocaleString('fr-FR', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Africa/Tunis' });
export const fmtTime = (iso) =>
  new Date(iso).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit', timeZone: 'Africa/Tunis' });
export const fmtDate = (iso) =>
  new Date(iso).toLocaleDateString('fr-FR', { dateStyle: 'long' });
