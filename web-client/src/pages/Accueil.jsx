import { Link } from 'react-router-dom';
import { api, graphql } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Badge, Empty, fmtDateTime, Icon, Skeleton, Stat, useFetch } from '../ui.jsx';

const demain = () => new Date(Date.now() + 86400000).toISOString().slice(0, 10);
const bonjour = () => {
  const h = new Date().getHours();
  return h < 6 ? 'Bonne nuit' : h < 18 ? 'Bonjour' : 'Bonsoir';
};
const sur = (fn) => fn().catch(() => null); // une panne partielle ne doit pas vider tout le tableau de bord

function Chargement() {
  return <div className="stats">{[0, 1, 2, 3].map((i) => <div className="stat" key={i}><Skeleton height={48} width={48} /><Skeleton height={34} width="60%" /></div>)}</div>;
}

// ------------------------------------------------------------------ patient

function AccueilPatient({ session }) {
  const { data, loading } = useFetch(async () => {
    const [rdv, ord, profil] = await Promise.all([
      sur(() => api(`/api/portal/appointments?patientId=${session.patientId}`)),
      sur(() => api(`/api/portal/patients/${session.patientId}/prescriptions`)),
      sur(() => api(`/api/portal/patients/${session.patientId}`)),
    ]);
    return { rdv: rdv || [], ord: ord || [], profil };
  }, [session.patientId]);

  const venir = (data?.rdv || []).filter((r) => r.statut === 'CONFIRME' && new Date(r.debut) > new Date());
  const prochain = venir[0];

  return (
    <>
      <section className="hero">
        <div>
          <h1>{bonjour()}{data?.profil ? `, ${data.profil.prenom}` : ''}</h1>
          <p>Votre espace santé : rendez-vous, ordonnances et droits d'assurance, au même endroit.</p>
        </div>
        <div className="page-actions">
          <Link className="btn" to="/rendez-vous"><Icon name="plus" size={18} />Prendre rendez-vous</Link>
          <Link className="btn btn-ghost" to="/droits"><Icon name="shield" size={18} />Mes droits</Link>
        </div>
      </section>

      {loading ? <Chargement /> : (
        <div className="stats">
          <Stat icon="calendar" tone="info" label="Prochain rendez-vous" value={prochain ? fmtDateTime(prochain.debut).split(',')[0] : 'Aucun'}
                hint={prochain ? `avec ${prochain.doctorId}` : 'Prenez-en un en 2 clics'} />
          <Stat icon="clock" tone="ok" label="Rendez-vous à venir" value={venir.length} />
          <Stat icon="pill" tone="warn" label="Ordonnances" value={data.ord.length} hint="en cours de validité" />
          <Stat icon="shield" tone="ok" label="Remboursement" value={data.profil ? `${data.profil.tauxRemboursement} %` : '–'} hint="taux CNAM" />
        </div>
      )}

      <div className="two">
        <section className="card">
          <h2><Icon name="calendar" size={18} />Prochains rendez-vous</h2>
          {venir.length === 0 ? <Empty icon="calendar" title="Aucun rendez-vous à venir">Choisissez un créneau avec le médecin de votre choix.</Empty> : (
            <div className="list">
              {venir.slice(0, 4).map((r) => (
                <div className="list-item" key={r.id}>
                  <div className="grow"><strong>{fmtDateTime(r.debut)}</strong><div className="muted small">{r.doctorId}{r.motif ? ` · ${r.motif}` : ''}</div></div>
                  {r.visioUrl && <a className="btn btn-sm btn-ghost" href={r.visioUrl} target="_blank" rel="noreferrer"><Icon name="video" size={16} />Visio</a>}
                </div>
              ))}
            </div>
          )}
        </section>
        <section className="card">
          <h2><Icon name="pill" size={18} />Dernières ordonnances</h2>
          {!data || data.ord.length === 0 ? <Empty icon="pill" title="Aucune ordonnance" /> : (
            <div className="list">
              {data.ord.slice(0, 3).map((o) => (
                <div className="list-item" key={o.id}>
                  <div className="grow"><strong>{o.medicaments.map((m) => m.nom).slice(0, 2).join(', ')}</strong>
                    <div className="muted small">{o.id} · médecin {o.doctorId}</div></div>
                </div>
              ))}
            </div>
          )}
          <Link to="/prescriptions" className="small">Voir toutes mes ordonnances →</Link>
        </section>
      </div>
    </>
  );
}

// ------------------------------------------------------------------ médecin

function AccueilMedecin({ session }) {
  const { data, loading } = useFetch(async () => {
    const [alertes, risque, interventions, agenda] = await Promise.all([
      sur(() => graphql('{ alerts(status: OPEN, limit: 6) { id patientId severity news2Score reason raisedAt patient { prenom nom } } }').then((r) => r.data.alerts)),
      sur(() => api('/api/portal/patients?niveauRisque=ELEVE')),
      sur(() => api('/api/orchestrator/interventions?limit=30')),
      sur(() => api('/api/portal/agenda?doctorId=DOC-001')),
    ]);
    return { alertes, risque, interventions, agenda };
  }, []);

  const iv = data?.interventions || [];
  const degrades = iv.filter((w) => w.status === 'DEGRADED' || w.status === 'FAILED').length;

  return (
    <>
      <section className="hero">
        <div>
          <h1>{bonjour()}, {session.user}</h1>
          <p>Vue d'ensemble de la surveillance : alertes ouvertes, patients à risque et interventions d'urgence.</p>
        </div>
        <div className="page-actions">
          <Link className="btn" to="/alertes"><Icon name="bell" size={18} />Alertes en direct</Link>
          <Link className="btn btn-ghost" to="/carte"><Icon name="map" size={18} />Carte des secours</Link>
        </div>
      </section>

      {loading ? <Chargement /> : (
        <div className="stats">
          <Stat icon="bell" tone={data.alertes && data.alertes.length ? 'bad' : 'ok'} label="Alertes ouvertes" value={data.alertes ? data.alertes.length : '–'}
                hint={data.alertes ? (data.alertes.length ? 'à traiter' : 'tout est calme') : 'service indisponible'} />
          <Stat icon="users" tone="warn" label="Patients à risque élevé" value={data.risque ? data.risque.length : '–'} />
          <Stat icon="activity" tone="info" label="Interventions récentes" value={data.interventions ? iv.length : '–'} />
          <Stat icon="warning" tone={degrades ? 'warn' : 'ok'} label="En mode dégradé ou en échec" value={data.interventions ? degrades : '–'} hint="repli utilisé" />
        </div>
      )}

      <div className="two">
        <section className="card">
          <h2><Icon name="bell" size={18} />Alertes ouvertes</h2>
          {!data?.alertes || data.alertes.length === 0 ? <Empty icon="check" title="Aucune alerte ouverte">Les nouvelles alertes apparaîtront ici automatiquement.</Empty> : (
            <div className="list">
              {data.alertes.map((a) => (
                <div className="list-item" key={a.id}>
                  <Badge value={a.severity} />
                  <div className="grow">
                    <Link to={`/patients/${a.patientId}`}><strong>{a.patient ? `${a.patient.prenom} ${a.patient.nom}` : a.patientId}</strong></Link>
                    <div className="muted small">NEWS2 {a.news2Score} · {fmtDateTime(a.raisedAt)}</div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
        <section className="card">
          <h2><Icon name="activity" size={18} />Dernières interventions</h2>
          {iv.length === 0 ? <Empty icon="activity" title="Aucune intervention" /> : (
            <div className="list">
              {iv.slice(0, 5).map((w) => (
                <div className="list-item" key={w.id}>
                  <div className="grow"><strong>{w.patientId}</strong><div className="muted small">{fmtDateTime(w.startedAt)}{w.ambulanceId ? ` · ${w.ambulanceId}` : ''}</div></div>
                  <Badge value={w.status} />
                </div>
              ))}
            </div>
          )}
          <Link to="/interventions" className="small">Toutes les interventions →</Link>
        </section>
      </div>

      <section className="card">
        <h2><Icon name="video" size={18} />Téléconsultations à venir</h2>
        {!data?.agenda || data.agenda.filter((c) => c.statut === 'CONFIRME').length === 0 ? <Empty icon="calendar" title="Aucune consultation à venir">Les rendez-vous pris par les patients apparaîtront ici, avec leur lien de visio.</Empty> : (
          <div className="list">
            {data.agenda.filter((c) => c.statut === 'CONFIRME').slice(0, 5).map((c) => (
              <div className="list-item" key={c.id}>
                <div className="grow">
                  <Link to={`/patients/${c.patientId}`}><strong>{c.patientName}</strong></Link>
                  <div className="muted small">{fmtDateTime(c.debut)}{c.motif ? ` · ${c.motif}` : ''}</div>
                </div>
                {c.visioUrl && <a className="btn btn-sm" href={c.visioUrl} target="_blank" rel="noreferrer"><Icon name="video" size={16} />Rejoindre la visio</a>}
              </div>
            ))}
          </div>
        )}
        <Link to="/agenda" className="small">Tout mon agenda →</Link>
      </section>
    </>
  );
}

// ------------------------------------------------------------------ administrateur

function AccueilAdmin({ session }) {
  const { data, loading } = useFetch(async () => {
    const [amb, iv, creneaux] = await Promise.all([
      sur(() => api('/api/portal/emergency/ambulances')),
      sur(() => api('/api/orchestrator/interventions?limit=30')),
      sur(() => api(`/api/portal/slots?date=${demain()}`)),
    ]);
    return { amb, iv, creneaux };
  }, []);

  const amb = data?.amb || [];
  const iv = data?.iv || [];
  const dispo = amb.filter((a) => a.statut === 'DISPONIBLE').length;
  const enCours = iv.filter((w) => w.status === 'RUNNING' || w.status === 'DEGRADED').length;
  const urgences = (data?.creneaux || []).filter((c) => c.urgence).length;
  const alertesAdmin = iv.filter((w) => w.adminAlert);

  return (
    <>
      <section className="hero">
        <div>
          <h1>{bonjour()}, {session.user}</h1>
          <p>Pilotage des opérations : flotte d'ambulances, interventions et capacité d'accueil.</p>
        </div>
        <div className="page-actions">
          <Link className="btn" to="/emergency/ambulances"><Icon name="truck" size={18} />Ambulances et urgences</Link>
          <Link className="btn btn-ghost" to="/carte"><Icon name="map" size={18} />Carte des secours</Link>
        </div>
      </section>

      {loading ? <Chargement /> : (
        <div className="stats">
          <Stat icon="truck" tone={data.amb ? (dispo ? 'ok' : 'bad') : 'muted'} label="Ambulances disponibles" value={data.amb ? `${dispo} / ${amb.length}` : '–'} />
          <Stat icon="activity" tone="info" label="Interventions en cours ou dégradées" value={data.iv ? enCours : '–'} />
          <Stat icon="clock" tone="warn" label="Créneaux d'urgence libres" value={data.creneaux ? urgences : '–'} hint="demain" />
          <Stat icon="warning" tone={alertesAdmin.length ? 'bad' : 'ok'} label="Alertes administrateur" value={data.iv ? alertesAdmin.length : '–'} hint="intervention manuelle" />
        </div>
      )}

      <div className="two">
        <section className="card">
          <h2><Icon name="activity" size={18} />Interventions récentes</h2>
          {iv.length === 0 ? <Empty icon="activity" title="Aucune intervention" /> : (
            <div className="list">
              {iv.slice(0, 6).map((w) => (
                <div className="list-item" key={w.id}>
                  <div className="grow"><strong>{w.patientId}</strong>
                    <div className="muted small">{fmtDateTime(w.startedAt)}{w.adminAlert ? ` · ${w.adminAlert}` : ''}</div></div>
                  <Badge value={w.status} />
                </div>
              ))}
            </div>
          )}
        </section>
        <section className="card">
          <h2><Icon name="truck" size={18} />Flotte</h2>
          {amb.length === 0 ? <Empty icon="truck" title="Flotte indisponible" /> : (
            <div className="list">
              {amb.map((a) => (
                <div className="list-item" key={a.id}><div className="grow"><strong>{a.id}</strong></div><Badge value={a.statut} /></div>
              ))}
            </div>
          )}
        </section>
      </div>
    </>
  );
}

export default function Accueil() {
  const { session } = useAuth();
  if (session.role === 'PATIENT') return <AccueilPatient session={session} />;
  if (session.role === 'MEDECIN') return <AccueilMedecin session={session} />;
  return <AccueilAdmin session={session} />;
}
