import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import api from '../api/axios';
import Navbar from '../components/Navbar';

const SEAT_COLORS = {
  VIP:     { avail:'#7e4d32', selected:'#efa75c', booked:'#302b29', text:'#efa75c' },
  PREMIUM: { avail:'#6a3945', selected:'#efa75c', booked:'#302b29', text:'#e7adba' },
  REGULAR: { avail:'#3c4548', selected:'#efa75c', booked:'#302b29', text:'#c4d2d5' },
};

export default function SeatSelection() {
  const { showId } = useParams();
  const navigate   = useNavigate();

  const [data, setData]           = useState(null);
  const [loading, setLoading]     = useState(true);
  const [selected, setSelected]   = useState([]);
  const [booking, setBooking]     = useState(false);
  const [error, setError]         = useState('');

  useEffect(() => { fetchSeats(); }, [showId]);

  const fetchSeats = async () => {
    setLoading(true);
    try {
      const res = await api.get(`/api/shows/${showId}/seats`);
      setData(res.data.data);
    } catch { setError('Failed to load seats.'); }
    finally { setLoading(false); }
  };

  const toggleSeat = (seat) => {
    if (seat.booked) return;
    setSelected(prev => {
      const already = prev.find(s => s.id === seat.id);
      if (already) return prev.filter(s => s.id !== seat.id);
      if (prev.length >= 8) { setError('Maximum 8 seats allowed!'); return prev; }
      setError('');
      return [...prev, seat];
    });
  };

  const seatSubtotal = selected.reduce((sum, seat) => sum + seat.price, 0);
  const fee = selected.length * (data?.convenienceFeePerSeat ?? 0);
  const totalPrice = seatSubtotal + fee;

  const handleProceed = async () => {
    if (selected.length === 0) { setError('Please select at least one seat.'); return; }
    setBooking(true); setError('');
    try {
      const res = await api.post('/api/bookings', {
        showId,
        seatNumbers: selected.map(s => s.seatNumber),
      });
      const bookingId = res.data.data?.id;
      navigate(`/payment/${bookingId}`);
    } catch (err) {
      setError(err.response?.data?.message || 'Booking failed. Some seats may have been taken.');
      fetchSeats(); setSelected([]);
    } finally { setBooking(false); }
  };

  if (loading) return (
    <div style={{ minHeight:'100vh', background:'#111010', display:'flex', alignItems:'center', justifyContent:'center' }}>
      <div><div style={spinner}/><p style={{ color:'#a99e97', textAlign:'center', marginTop:'16px' }}>Loading seats...</p></div>
    </div>
  );

  const seats  = data?.seats || [];
  const show   = data?.show;
  const movie  = data?.movie;
  const theatre = data?.theatre;
  const showStarted = show
    ? new Date(`${show.showDate}T${show.showTime}`).getTime() <= Date.now()
    : false;

  // Group by row
  const rows = [...new Set(seats.map(seat => seat.row))].sort();
  const seatsByRow = {};
  rows.forEach(r => {
    seatsByRow[r] = seats.filter(s => s.row === r)
                         .sort((a,b) => {
                           const numA = parseInt(a.seatNumber.slice(1));
                           const numB = parseInt(b.seatNumber.slice(1));
                           return numA - numB;
                         });
  });



  return (
    <div style={{ minHeight:'100vh', background:'#111010', fontFamily:"'Segoe UI',sans-serif" }}>
      <Navbar theme="user"/>

      {/* Show header */}
      <div style={{ background:'#0d0d1a', padding:'16px 24px', borderBottom:'1px solid #ffffff11' }}>
        <div style={{ maxWidth:'1200px', margin:'0 auto' }}>
          <button onClick={() => navigate(-1)} style={{ background:'none', border:'none', color:'#a99e97', cursor:'pointer', fontSize:'13px', marginBottom:'6px' }}>← Back</button>
          <h2 style={{ color:'#fff', margin:'0 0 4px', fontSize:'18px', fontWeight:'900' }}>
            🎬 {movie?.title}
          </h2>
          <p style={{ color:'#a99e97', margin:0, fontSize:'13px' }}>
            🎪 {theatre?.name} · 📅 {show?.showDate} · ⏰ {show?.showTime?.slice(0,5)} · 💰 From ₹{show?.price}
          </p>
        </div>
      </div>

      <div className="seat-layout">

        {/* SEAT GRID */}
        <div style={{ flex:1, padding:'24px', overflowX:'auto' }}>

          {/* SCREEN */}
          <div style={{ textAlign:'center', marginBottom:'28px' }}>
            <div style={{
              display:'inline-block', padding:'8px 80px 18px',
              background:'linear-gradient(180deg, rgba(255,255,255,0.15) 0%, transparent 100%)',
              borderRadius:'0 0 50% 50% / 0 0 30px 30px',
              borderBottom:'2px solid rgba(255,255,255,0.2)',
              color:'rgba(255,255,255,0.5)', fontSize:'12px', letterSpacing:'6px',
              fontWeight:'700', width:'min(500px, 90%)',
            }}>S C R E E N</div>
          </div>

          {/* Legend */}
          <div style={{ display:'flex', justifyContent:'center', gap:'20px', marginBottom:'20px', flexWrap:'wrap' }}>
            {[
              { type:'VIP', label:'VIP', color:SEAT_COLORS.VIP.avail },
              { type:'PREMIUM', label:'Premium', color:SEAT_COLORS.PREMIUM.avail },
              { type:'REGULAR', label:'Regular', color:SEAT_COLORS.REGULAR.avail },
              { type:'SELECTED', label:'Selected', color:'#efa75c' },
              { type:'BOOKED',  label:'Booked',                  color:'#333'    },
            ].map(l => (
              <div key={l.type} style={{ display:'flex', alignItems:'center', gap:'6px' }}>
                <div style={{ width:'20px', height:'20px', borderRadius:'4px', background:l.color }}/>
                <span style={{ color:'#a99e97', fontSize:'12px' }}>{l.label}</span>
              </div>
            ))}
          </div>

          {/* Seat rows */}
          {error && (
            <div style={{
              background:'#ff446620', border:'1px solid #ff4466',
              color:'#ff4466', padding:'10px 16px', borderRadius:'8px',
              marginBottom:'16px', textAlign:'center', fontSize:'13px',
            }}>{error}</div>
          )}

          {showStarted && (
            <div style={{
              background:'#ff990022', border:'1px solid #ff9900',
              color:'#ffcc66', padding:'10px 16px', borderRadius:'8px',
              marginBottom:'16px', textAlign:'center', fontSize:'13px',
            }}>This show has already started. Seat booking is disabled.</div>
          )}

          <div style={{ display:'flex', flexDirection:'column', gap:'6px' }}>
            {rows.map(row => {
              const rowSeats = seatsByRow[row] || [];

              return (
                <div key={row} style={{ display:'flex', alignItems:'center', gap:'6px' }}>
                  {/* Row label */}
                  <div style={{
                    width:'24px', textAlign:'center', color: "#e7d6ca",
                    fontSize:'13px', fontWeight:'800', flexShrink:0,
                  }}>{row}</div>

                  {/* Aisle gap in middle */}
                  <div style={{ display:'flex', gap:'4px', flexWrap:'nowrap' }}>
                    {rowSeats.slice(0,7).map(seat => renderSeat(seat, selected, toggleSeat))}
                  </div>
                  <div style={{ width:'12px' }}/>
                  <div style={{ display:'flex', gap:'4px', flexWrap:'nowrap' }}>
                    {rowSeats.slice(7).map(seat => renderSeat(seat, selected, toggleSeat))}
                  </div>
                </div>
              );
            })}
          </div>

          {/* Price legend */}
          <div style={{ display:'flex', justifyContent:'center', gap:'24px', marginTop:'20px', flexWrap:'wrap' }}>
            {[
              { label:'VIP',     price: show ? show.price * 2 : '—'   },
              { label:'PREMIUM', price: show ? show.price * 1.5 : '—'  },
              { label:'REGULAR', price: show ? show.price    : '—'     },
            ].map(p => (
              <span key={p.label} style={{ color:'#a99e97', fontSize:'12px' }}>
                {p.label}: ₹{p.price}
              </span>
            ))}
          </div>
        </div>

        {/* RIGHT PANEL */}
        <div className="seat-summary">
          <h3 style={{ color:'#fff', margin:'0 0 16px', fontSize:'15px', fontWeight:'800' }}>
            🎫 Selected Seats ({selected.length}/8)
          </h3>

          {selected.length === 0 ? (
            <p style={{ color:'#445566', fontSize:'13px' }}>Click seats to select them</p>
          ) : (
            <>
              <div style={{ display:'flex', flexDirection:'column', gap:'8px', marginBottom:'16px' }}>
                {selected.map(s => (
                  <div key={s.id} style={{
                    display:'flex', justifyContent:'space-between', alignItems:'center',
                    background:'rgba(255,255,255,0.04)', borderRadius:'8px', padding:'8px 12px',
                  }}>
                    <div>
                      <div style={{ color:'#fff', fontWeight:'700', fontSize:'14px' }}>{s.seatNumber}</div>
                      <div style={{ color:SEAT_COLORS[s.seatType]?.text || '#888', fontSize:'11px' }}>
                        {s.seatType}
                      </div>
                    </div>
                    <div style={{ color:'#efa75c', fontWeight:'800' }}>₹{s.price}</div>
                  </div>
                ))}
              </div>

              <div style={{ borderTop:'1px solid #ffffff11', paddingTop:'12px', marginBottom:'16px' }}>
                <div style={{ display:'flex', justifyContent:'space-between', color:'#a99e97', fontSize:'13px', marginBottom:'4px' }}>
                  <span>Seats ({selected.length})</span>
                  <span>₹{seatSubtotal}</span>
                </div>
                <div style={{ display:'flex', justifyContent:'space-between', color:'#a99e97', fontSize:'13px' }}>
                  <span>Convenience fee</span><span>₹{fee}</span>
                </div>
                <div style={{ display:'flex', justifyContent:'space-between', color:'#fff', fontSize:'16px', fontWeight:'900' }}>
                  <span>Total</span>
                  <span style={{ color:'#efa75c' }}>₹{totalPrice}</span>
                </div>
              </div>

              <button
                onClick={handleProceed}
                disabled={booking || showStarted}
                style={{
                  width:'100%', padding:'14px', borderRadius:'12px', border:'none',
                  background: (booking || showStarted) ? '#1a3a3a' : 'linear-gradient(135deg,#efa75c,#a74430)',
                  color:'#fff', fontWeight:'900', fontSize:'15px', cursor: booking ? 'not-allowed' : 'pointer',
                  boxShadow: booking ? 'none' : '0 4px 20px #efa75c44',
                  transition:'all 0.2s',
                }}>
                {showStarted ? 'Show started' : booking ? 'Reserving seats...' : 'Reserve seats'}
              </button>

              <button
                onClick={() => { setSelected([]); setError(''); }}
                style={{
                  width:'100%', padding:'10px', marginTop:'8px', borderRadius:'10px',
                  background:'transparent', border:'1px solid #ffffff22',
                  color:'#a99e97', fontSize:'13px', cursor:'pointer',
                }}>
                Clear Selection
              </button>
            </>
          )}

          <div style={{ marginTop:'20px', padding:'12px', background:'rgba(255,255,255,0.02)', borderRadius:'10px' }}>
            <div style={{ color:'#a99e97', fontSize:'12px', lineHeight:'1.6' }}>
              <div>Available: <span style={{ color:'#00ff88' }}>{data?.availableCount || 0}</span></div>
              <div>Booked: <span style={{ color:'#ff4466' }}>{data?.bookedCount || 0}</span></div>
              <div>Total: <span style={{ color:'#fff' }}>{data?.totalSeats ?? 0}</span></div>
            </div>
          </div>
        </div>
      </div>
      <style>{`@keyframes spin{to{transform:rotate(360deg)}}`}</style>
    </div>
  );
}

function renderSeat(seat, selected, toggleSeat) {
  const colors = SEAT_COLORS[seat.seatType] ?? SEAT_COLORS.REGULAR;
  const isSelected = selected.some(s => s.id === seat.id);
  const bg = seat.booked ? colors.booked
           : isSelected  ? colors.selected
           :               colors.avail;
  return (
    <button type="button" key={seat.id} aria-pressed={isSelected} disabled={seat.booked}
      aria-label={seat.seatNumber}
      title={`${seat.seatNumber} (${seat.seatType}) ₹${seat.price}${seat.booked?' - BOOKED':''}`}
      onClick={() => toggleSeat(seat)}
      style={{
        width:'28px', height:'28px', borderRadius:'5px 5px 3px 3px',
        background: bg,
        border: isSelected ? `2px solid ${colors.selected}` : '1px solid rgba(255,255,255,0.08)',
        cursor: seat.booked ? 'not-allowed' : 'pointer',
        display:'flex', alignItems:'center', justifyContent:'center',
        fontSize:'9px', color:isSelected ? '#151210' : '#fff',
        transition:'transform 0.1s',
        transform: isSelected ? 'scale(1.15)' : 'scale(1)',
      }}>
      {seat.seatNumber}
    </button>
  );
}

const spinner = {
  width:'36px', height:'36px', margin:'0 auto',
  border:'3px solid #ffffff11', borderTop:'3px solid #efa75c',
  borderRadius:'50%', animation:'spin 0.8s linear infinite',
};
