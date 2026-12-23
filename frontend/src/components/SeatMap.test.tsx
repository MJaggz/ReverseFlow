import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { SeatMap } from './SeatMap';

describe('SeatMap', () => {
  it('renders available seats and emits a selection action', () => {
    const onToggle = vi.fn();
    render(<SeatMap seats={[{ eventSeatId: 'event-seat-1', seatId: 'seat-1', section: 'Orchestra', rowLabel: 'Row 1', seatNumber: 1, mapX: 1, mapY: 1, state: 'AVAILABLE' }]} selected={new Set()} onToggle={onToggle} />);

    fireEvent.click(screen.getByRole('button', { name: /orchestra row 1 seat 1/i }));

    expect(onToggle).toHaveBeenCalledWith('event-seat-1');
  });
});
