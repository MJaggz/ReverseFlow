import type { SeatAvailability } from '../types';

export function SeatMap({ seats, selected, onToggle }: { seats: SeatAvailability[]; selected: Set<string>; onToggle: (id: string) => void }) {
  const sections = [...new Set(seats.map(seat => seat.section))];
  return <div className="seat-map" role="region" aria-label="Interactive seat map">
    <div className="stage">STAGE</div>
    {sections.map(section => <section className="seat-section" key={section}><div className="section-label">{section}</div><div className="seat-grid">{seats.filter(seat => seat.section === section).map(seat => {
      const isSelected = selected.has(seat.eventSeatId); const available = seat.state === 'AVAILABLE';
      return <button key={seat.eventSeatId} type="button" aria-label={`${section} ${seat.rowLabel} seat ${seat.seatNumber}, ${isSelected ? 'selected' : seat.state.toLowerCase()}`} disabled={!available && !isSelected} className={`seat ${seat.state.toLowerCase()} ${isSelected ? 'selected' : ''}`} onClick={() => onToggle(seat.eventSeatId)}>{seat.seatNumber}</button>;
    })}</div></section>)}
    <div className="seat-legend"><span><i className="legend-dot available" />Available</span><span><i className="legend-dot selected" />Selected</span><span><i className="legend-dot held" />Unavailable</span></div>
  </div>;
}
