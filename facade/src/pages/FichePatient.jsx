import { Link, useParams } from 'react-router-dom';
import { api, graphql } from '../api.js';
import { Avatar, Badge, Empty, ErrorBox, fmtDateTime, Icon, Loading, PageTitle, Sparkline, useFetch, vitalTone } from '../ui.jsx';

// Une seule requête GraphQL pour les constantes, les alertes ouvertes et le traitement (contracts/vigie.graphql)
const BILAN_MEDECIN = `query DossierClinique($id: ID!) {
  dossierClinique(id: $id) {
    dernierReleve { measuredAt heartRate respRate spo2 systolicBp diastolicBp temperature onOxygen consciousness }
    constantes(limit: 30) { measuredAt heartRate respRate spo2 systolicBp }
    signaux(status: OPEN) { id raisedAt severity news2Score reason trendWorsening }
    traitement { ordonnances { id date doctorId medicaments { nom posologie dureeJours } } }
  }
}`;

const CONSCIENCE = {
  ALERT: 'Éveillé', CONFUSION: 'Confus', VOICE: 'Répond à la voix', PAIN: 'Répond à la douleur', UNRESPONSIVE: 'Inconscient',
};

function Constantes({ v, serie }) {
  // [libellé, valeur, unité, clé de seuil, série pour la courbe]
  const items = [
    ['Pouls', v.heartRate, '/min', 'pouls', serie.map((x) => x.heartRate)],
    ['Saturation O2', v.spo2, '%', 'spo2', serie.map((x) => x.spo2)],
    ['Fréq. respiratoire', v.respRate, '/min', 'fr', serie.map((x) => x.respRate)],
    ['Tension systolique', v.systolicBp, 'mmHg', 'pas', serie.map((x) => x.systolicBp)],
    ['Température', v.temperature, '°C', 'temp', null],
  ];
  return (
    <>
      <div className="vitals">
        {items.map(([nom, val, unite, cle, courbe]) => {
          const ton = vitalTone(cle, val);
          return (
            <div className={`vital t-${ton}`} key={nom}>
              <span>{nom}</span>
              <b>{val ?? '-'} <small className="muted">{unite}</small></b>
              {courbe && <Sparkline values={[...courbe].reverse()} width={130} height={34} tone={ton} />}
            </div>
          );
        })}
        <div className={`vital t-${v.consciousness && v.consciousness !== 'ALERT' ? 'bad' : 'ok'}`}>
          <span>Conscience</span><b>{CONSCIENCE[v.consciousness] || v.consciousness}</b>
          {v.onOxygen && <span>sous oxygène</span>}
        </div>
      </div>
      <p className="muted small">Releve du {fmtDateTime(v.measuredAt)} · courbes : 30 dernières mesures</p>
    </>
  );
}

export default function FichePatient() {
  const { id } = useParams();
  const patient = useFetch(() => api(`/api/guichet/assures/${id}`), [id]);
  const fiche = useFetch(() => graphql(BILAN_MEDECIN, { id }), [id]);
  // Dernière intervention d'urgence (orchestrateur) : étapes et résumé de la fiche ; absente si le service est arrêté
  const intervention = useFetch(() => api(`/api/regulation/interventions?patientId=${id}&limit=1`).catch(() => []), [id]);
  const derniere = intervention.data?.[0];
  // Repli : si le GraphQL est indisponible, les ordonnances viennent directement du REST
  const ordonnancesRest = useFetch(() => (fiche.error ? api(`/api/guichet/assures/${id}/ordonnances`) : Promise.resolve(null)),
    [id, fiche.error]);

  const p = fiche.data?.data?.dossierClinique;
  const ordonnances = p?.traitement?.ordonnances ?? ordonnancesRest.data ?? [];

  return (
    <>
      <p className="muted small"><Link to="/assures">Patients</Link> / {id}</p>
      <div className="patient-head">
        <Avatar name={patient.data ? `${patient.data.prenom} ${patient.data.nom}` : id} size={64} />
        <div className="grow">
          <h1>{patient.data ? `${patient.data.prenom} ${patient.data.nom}` : id}</h1>
          <p className="muted">{id}{patient.data ? ` · ${patient.data.service} · ${patient.data.pathologie}` : ''}</p>
        </div>
        {patient.data && <Badge value={patient.data.niveauRisque} />}
      </div>
      {patient.loading && <Loading />}
      <ErrorBox error={patient.error} />
      {patient.data && (
        <section className="card">
          <h2>Profil</h2>
          <dl className="dl">
            <dt>Sexe</dt><dd>{patient.data.sexe}</dd>
            <dt>Date de naissance</dt><dd>{new Date(patient.data.dateNaissance).toLocaleDateString('fr-FR')}</dd>
            <dt>Service</dt><dd>{patient.data.service}</dd>
            <dt>Pathologie</dt><dd>{patient.data.pathologie}</dd>
            <dt>Niveau de risque</dt><dd><Badge value={patient.data.niveauRisque} /></dd>
            <dt>N° d'assuré</dt><dd>{patient.data.numeroAssure} ({patient.data.tauxRemboursement} %)</dd>
          </dl>
        </section>
      )}

      {fiche.loading && <Loading>Chargement des constantes et des alertes…</Loading>}
      {fiche.error && (
        <div className="alert alert-error">
          <strong>Constantes et alertes indisponibles</strong>
          <p>{fiche.error.message} Le profil et les ordonnances restent affichés.</p>
        </div>
      )}
      {fiche.data?.errors?.length > 0 && (
        <div className="alert alert-info"><strong>Données partielles</strong><p>{fiche.data.errors.map((e) => e.message).join(' ; ')}</p></div>
      )}

      {p && (
        <>
          <section className="card">
            <h2>Dernières constantes</h2>
            {p.dernierReleve ? <Constantes v={p.dernierReleve} serie={p.constantes || []} /> : <Empty icon="activity" title="Aucune mesure reçue">Les constantes apparaîtront dès que le capteur enverra des données.</Empty>}
          </section>
          <section className="card">
            <h2>Alertes ouvertes</h2>
            {p.signaux.length === 0 ? <Empty icon="check" title="Aucune alerte ouverte" /> : (
              <table>
                <thead><tr><th>Date</th><th>Gravité</th><th>NEWS2</th><th>Motif</th></tr></thead>
                <tbody>
                  {p.signaux.map((a) => (
                    <tr key={a.id}>
                      <td>{fmtDateTime(a.raisedAt)}</td><td><Badge value={a.severity} /></td>
                      <td>{a.news2Score}</td><td>{a.reason}{a.trendWorsening ? ' (dégradation progressive)' : ''}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </section>
        </>
      )}

      {derniere && (
        <section className={`card alert-card sev-${derniere.severity}`}>
          <div className="row spread">
            <h2>Dernière intervention d'urgence <Badge value={derniere.status} /></h2>
            <span className="muted small">{fmtDateTime(derniere.startedAt)}</span>
          </div>
          {derniere.dossier?.triage && (
            <p>
              <Badge value={derniere.dossier.triage.riskLevel} /> <strong>Risque {derniere.dossier.triage.riskScore}/100</strong>
              {' '}· {derniere.dossier.triage.summary}{' '}
              <span className="muted small">(résumé : {derniere.dossier.triage.source})</span>
            </p>
          )}
          <div className="steps">
            {derniere.steps.map((s) => (
              <div className="step" key={s.name}><strong>{s.name.replaceAll('_', ' ').toLowerCase()}</strong> <Badge value={s.status} />
                <small>{s.detail || '...'}</small></div>
            ))}
          </div>
          {derniere.adminAlert && <p className="alert alert-error">{derniere.adminAlert}</p>}
        </section>
      )}

      <section className="card">
        <h2>Traitement (ordonnances)</h2>
        {ordonnances.length === 0 ? <p className="muted">Aucune ordonnance.</p> : (
          <ul>
            {ordonnances.map((o) => (
              <li key={o.id}><strong>{o.id}</strong> ({o.date}) : {o.medicaments.map((m) => `${m.nom} - ${m.posologie}`).join(' ; ')}</li>
            ))}
          </ul>
        )}
      </section>
    </>
  );
}
