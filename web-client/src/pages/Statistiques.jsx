import { api, graphql } from '../api.js';
import { Barres, Donut, Histogramme } from '../charts.jsx';
import { Empty, ErrorBox, Loading, PageTitle, Stat, useFetch } from '../ui.jsx';

const sur = (fn) => fn().catch(() => null);

const RISQUE = [['FAIBLE', 'Faible', 'var(--ok)'], ['MOYEN', 'Moyen', 'var(--warn)'], ['ELEVE', 'Élevé', 'var(--bad)']];
const GRAVITE = [['FAIBLE', 'Faible', 'var(--ok)'], ['MOYENNE', 'Moyenne', 'var(--info)'], ['ELEVEE', 'Élevée', 'var(--warn)'], ['CRITIQUE', 'Critique', 'var(--bad)']];
const STATUT_INTERVENTION = [['COMPLETED', 'Terminées', 'var(--ok)'], ['DEGRADED', 'Mode dégradé', 'var(--warn)'], ['FAILED', 'Échecs', 'var(--bad)'], ['RUNNING', 'En cours', 'var(--info)']];
const STATUT_AMBULANCE = [['DISPONIBLE', 'Disponibles', 'var(--ok)'], ['EN_INTERVENTION', 'En intervention', 'var(--bad)'], ['HORS_SERVICE', 'Hors service', 'var(--muted)']];

const compter = (liste, cle, valeur) => liste.filter((x) => x[cle] === valeur).length;

function dureeMoyenneSecondes(interventions) {
  const d = interventions.filter((w) => w.startedAt && w.endedAt).map((w) => (new Date(w.endedAt) - new Date(w.startedAt)) / 1000);
  return d.length ? d.reduce((a, b) => a + b, 0) / d.length : null;
}

/** Alertes des 24 dernières heures, une barre par heure (de la plus ancienne à la plus récente). */
function alertesParHeure(alertes) {
  const maintenant = Date.now();
  const cases = Array.from({ length: 24 }, (_, i) => ({ label: `il y a ${23 - i} h`, value: 0 }));
  alertes.forEach((a) => {
    const h = Math.floor((maintenant - new Date(a.raisedAt)) / 3600000);
    if (h >= 0 && h < 24) cases[23 - h].value += 1;
  });
  return cases;
}

export default function Statistiques() {
  const { data, loading, error } = useFetch(async () => {
    const [patients, alertes, interventions, ambulances] = await Promise.all([
      sur(() => api('/api/portal/patients')),
      sur(() => graphql('{ alerts(limit: 200) { severity news2Score raisedAt status } }').then((r) => r.data.alerts)),
      sur(() => api('/api/orchestrator/interventions?limit=100')),
      sur(() => api('/api/portal/emergency/ambulances')),
    ]);
    return { patients, alertes, interventions, ambulances };
  }, []);

  if (loading) return <Loading>Calcul des statistiques…</Loading>;
  if (error) return <ErrorBox error={error} />;
  const { patients, alertes, interventions, ambulances } = data;

  const ouvertes = alertes ? alertes.filter((a) => a.status === 'OPEN') : [];
  const news2Moyen = ouvertes.length ? (ouvertes.reduce((s, a) => s + (a.news2Score || 0), 0) / ouvertes.length).toFixed(1) : '–';
  const duree = interventions ? dureeMoyenneSecondes(interventions) : null;
  const reussies = interventions && interventions.length
    ? Math.round((interventions.filter((w) => w.status === 'COMPLETED').length / interventions.length) * 100) : null;

  return (
    <>
      <PageTitle title="Statistiques" subtitle="Vue d'ensemble de la patientèle, des alertes, des interventions et des secours" />

      <div className="stats">
        <Stat icon="users" tone="info" label="Patients suivis" value={patients ? patients.length : '–'} />
        <Stat icon="bell" tone={ouvertes.length ? 'bad' : 'ok'} label="Alertes ouvertes" value={alertes ? ouvertes.length : '–'}
              hint={alertes ? `NEWS2 moyen : ${news2Moyen}` : 'service indisponible'} />
        <Stat icon="activity" tone="ok" label="Interventions réussies" value={reussies == null ? '–' : `${reussies} %`} hint={interventions ? `sur ${interventions.length}` : undefined} />
        <Stat icon="clock" tone="info" label="Durée moyenne d'une intervention" value={duree == null ? '–' : `${duree.toFixed(1)} s`} />
      </div>

      <div className="two">
        <section className="card">
          <h2>Patients par niveau de risque</h2>
          {patients ? <Donut data={RISQUE.map(([k, l, c]) => ({ label: l, value: compter(patients, 'niveauRisque', k), color: c }))} />
            : <Empty icon="users" title="Données indisponibles" />}
        </section>
        <section className="card">
          <h2>Alertes par gravité</h2>
          {alertes ? <Barres data={GRAVITE.map(([k, l, c]) => ({ label: l, value: compter(alertes, 'severity', k), color: c }))} />
            : <Empty icon="bell" title="Données indisponibles" />}
        </section>
      </div>

      <section className="card">
        <h2>Alertes des 24 dernières heures</h2>
        {alertes ? (
          <>
            <Histogramme data={alertesParHeure(alertes)} color="var(--bad)" />
            <div className="histo-axis"><span>il y a 24 h</span><span>maintenant</span></div>
          </>
        ) : <Empty icon="bell" title="Données indisponibles" />}
      </section>

      <div className="two">
        <section className="card">
          <h2>Interventions par résultat</h2>
          {interventions ? (interventions.length === 0
            ? <Empty icon="activity" title="Aucune intervention">Lancez un scénario du simulateur pour en voir apparaître.</Empty>
            : <Donut data={STATUT_INTERVENTION.map(([k, l, c]) => ({ label: l, value: compter(interventions, 'status', k), color: c }))} />)
            : <Empty icon="activity" title="Données indisponibles" />}
        </section>
        <section className="card">
          <h2>Parc d'ambulances</h2>
          {ambulances ? <Barres data={STATUT_AMBULANCE.map(([k, l, c]) => ({ label: l, value: compter(ambulances, 'statut', k), color: c }))} />
            : <Empty icon="truck" title="Données indisponibles" />}
        </section>
      </div>
    </>
  );
}
