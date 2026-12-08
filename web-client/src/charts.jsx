// Graphiques SVG sans dépendance : anneau, barres horizontales, histogramme.

export function Donut({ data, size = 170, centre }) {
  const total = data.reduce((s, d) => s + d.value, 0);
  const r = 62;
  const c = 2 * Math.PI * r;
  let decalage = 0;
  return (
    <div className="chart-donut">
      <svg width={size} height={size} viewBox="0 0 170 170" role="img" aria-label="Répartition">
        <circle cx="85" cy="85" r={r} fill="none" stroke="var(--border)" strokeWidth="22" />
        {total > 0 && data.filter((d) => d.value > 0).map((d) => {
          const part = (d.value / total) * c;
          const el = (
            <circle key={d.label} cx="85" cy="85" r={r} fill="none" stroke={d.color} strokeWidth="22"
                    strokeDasharray={`${part} ${c - part}`} strokeDashoffset={-decalage} transform="rotate(-90 85 85)" />
          );
          decalage += part;
          return el;
        })}
        <text x="85" y="82" textAnchor="middle" className="donut-total">{centre ?? total}</text>
        <text x="85" y="102" textAnchor="middle" className="donut-sub">au total</text>
      </svg>
      <ul className="legend">
        {data.map((d) => (
          <li key={d.label}><i style={{ background: d.color }} />{d.label}<strong>{d.value}</strong></li>
        ))}
      </ul>
    </div>
  );
}

/** Barres horizontales : [{label, value, color}] */
export function Barres({ data }) {
  const max = Math.max(1, ...data.map((d) => d.value));
  return (
    <div className="bars">
      {data.map((d) => (
        <div className="bar-row" key={d.label}>
          <span className="bar-label">{d.label}</span>
          <span className="bar-track"><span className="bar-fill" style={{ width: `${(d.value / max) * 100}%`, background: d.color }} /></span>
          <strong className="bar-value">{d.value}</strong>
        </div>
      ))}
    </div>
  );
}

/** Histogramme vertical : [{label, value}] avec une couleur unique. */
export function Histogramme({ data, color = 'var(--primary)', height = 150 }) {
  const max = Math.max(1, ...data.map((d) => d.value));
  const l = 100 / data.length;
  return (
    <svg className="histo" viewBox={`0 0 100 ${height / 3}`} preserveAspectRatio="none" style={{ height }} role="img" aria-label="Histogramme">
      {data.map((d, i) => {
        const h = (d.value / max) * (height / 3 - 6);
        return <rect key={i} x={i * l + l * 0.15} y={height / 3 - h} width={l * 0.7} height={h} rx="0.6" fill={color}><title>{`${d.label} : ${d.value}`}</title></rect>;
      })}
    </svg>
  );
}
