import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';
import { Badge, Empty, ErrorBox, fmtDateTime, Icon, Loading, PageTitle, useFetch } from '../ui.jsx';

const MEDECINS = ['DOC-001', 'DOC-002', 'DOC-003'];

/** Agenda du médecin : consultations à venir et accès direct à la salle de visio. */
export default function Agenda() {
  const [doctorId, setDoctorId] = useState(MEDECINS[0]);
  const agenda = useFetch(() => api(`/api/portal/agenda?doctorId=${doctorId}`), [doctorId]);
  const [erreur, setErreur] = useState(null);

  async function terminer(id) {
    setErreur(null);
    try {
      await api(`/api/portal/appointments/${id}/complete`, { method: 'POST' });
      agenda.reload();
    } catch (e) {
      setErreur(e);
    }
  }

  return (
    <>
      <PageTitle title="Mon agenda" subtitle="Consultations à venir et téléconsultations">
        <label className="inline">Médecin{' '}
          <select value={doctorId} onChange={(e) => setDoctorId(e.target.value)}>
            {MEDECINS.map((m) => <option key={m}>{m}</option>)}
          </select>
        </label>
      </PageTitle>

      <section className="card">
        <h2>Consultations</h2>
        <ErrorBox error={erreur} />
        {agenda.loading && <Loading />}
        <ErrorBox error={agenda.error} />
        {agenda.data && (agenda.data.length === 0 ? (
          <Empty icon="calendar" title="Aucune consultation à venir">Les rendez-vous pris par les patients apparaîtront ici.</Empty>
        ) : (
          <table>
            <thead><tr><th>Date</th><th>Patient</th><th>Motif</th><th>Statut</th><th /></tr></thead>
            <tbody>
              {agenda.data.map((c) => (
                <tr key={c.id}>
                  <td>{fmtDateTime(c.debut)}</td>
                  <td><Link to={`/patients/${c.patientId}`}>{c.patientName}</Link> <span className="muted">{c.patientId}</span></td>
                  <td>{c.motif || '-'}</td>
                  <td><Badge value={c.statut} /></td>
                  <td>
                    {c.visioUrl && (
                      <a className="btn btn-sm" href={c.visioUrl} target="_blank" rel="noreferrer">
                        <Icon name="video" size={16} />Rejoindre la visio
                      </a>
                    )}{' '}
                    {c.statut === 'CONFIRME' && (
                      <button className="btn btn-sm btn-ghost" onClick={() => terminer(c.id)}>
                        <Icon name="check" size={16} />Terminer
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ))}
      </section>
    </>
  );
}
