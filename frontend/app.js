const $ = s => document.querySelector(s);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const today = new Date().toISOString().slice(0, 10);
const PROPERTY_IMAGES = {
  Room: 'https://images.unsplash.com/photo-1611892440504-42a792e24d32?auto=format&fit=crop&w=900&q=85',
  Apartment: 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85',
  Villa: 'https://images.unsplash.com/photo-1613490493576-7fde63acd811?auto=format&fit=crop&w=900&q=85',
  Hostel: 'https://images.unsplash.com/photo-1555854877-bab0e564b8d5?auto=format&fit=crop&w=900&q=85'
};
const rs = n => '₹' + Number(n).toLocaleString('en-IN');
let user = JSON.parse(sessionStorage.getItem('user') || 'null');

async function api(url, method = 'GET', data) {
  const res = await fetch(url, { method, headers: { 'X-Token': user ? user.token : '' }, body: data ? new URLSearchParams(data) : undefined });
  const body = await res.json();
  if (res.status === 401) { logout(true); }
  if (!res.ok) throw new Error(body.error || 'Something went wrong');
  return body;
}

// ---------- navigation / auth ----------
function go(v) {
  document.querySelectorAll('nav button[data-v],section').forEach(e => e.classList.remove('on'));
  document.querySelector(`nav button[data-v=${v}]`).classList.add('on'); $('#' + v).classList.add('on');
  if (v === 'trips') loadTrips(); if (v === 'host') loadHost();
}
document.querySelectorAll('nav button[data-v]').forEach(b => b.onclick = () => go(b.dataset.v));
const openModal = html => { $('#mbox').innerHTML = '<button class="x" onclick="closeModal()">×</button>' + html; $('#modal').classList.add('on'); };
const closeModal = () => $('#modal').classList.remove('on');
$('#modal').onclick = e => { if (e.target.id === 'modal') closeModal(); };

function refreshAuth() { $('#authBtn').textContent = user ? `Logout (${user.name.split(' ')[0]})` : 'Login'; }
$('#authBtn').onclick = () => user ? logout() : authModal();
function logout(silent) { user = null; sessionStorage.removeItem('user'); refreshAuth(); if (!silent) go('explore'); else authModal(); }

function authModal(reg) {
  openModal(`<h3>${reg ? 'Create account' : 'Login'}</h3><form class="f" id="fAuth">
  ${reg ? '<input name="name" placeholder="Full name" required>' : ''}<input name="email" type="email" placeholder="Email" required>
  <input name="password" type="password" placeholder="Password (min 6)" required>
  ${reg ? '<select name="role"><option value="guest">I want to book stays</option><option value="host">I want to host</option></select>' : ''}
  <button class="btn">${reg ? 'Register' : 'Login'}</button><div id="aMsg" class="err"></div>
  <div class="m">${reg ? 'Have an account? <a href="#" id="sw">Login</a>' : 'New here? <a href="#" id="sw">Create account</a><br>Demo: guest@stay.com / guest123 · host@stay.com / host123'}</div></form>`);
  $('#sw').onclick = e => { e.preventDefault(); authModal(!reg); };
  $('#fAuth').onsubmit = async e => {
    e.preventDefault();
    try {
      const d = Object.fromEntries(new FormData(e.target));
      if (reg) { await api('/api/register', 'POST', d); delete d.name; delete d.role; }
      user = await api('/api/login', 'POST', d);
      sessionStorage.setItem('user', JSON.stringify(user)); refreshAuth(); closeModal();
    } catch (x) { $('#aMsg').textContent = x.message; }
  };
}

// ---------- explore ----------
const stars = r => '<span class="star">' + '★'.repeat(Math.round(r)) + '☆'.repeat(5 - Math.round(r)) + '</span>';
async function search() {
  const f = $('#fSearch');
  const p = new URLSearchParams({ city: f.city.value.trim(), from: f.from.value, to: f.to.value, guests: f.guests.value || 1, type: $('#type').value, sort: $('#sort').value });
  if ($('#max').value) p.set('max', $('#max').value);
  $('#grid').innerHTML = '<div class="loading-state">Finding lovely places to stay…</div>';
  try {
    const list = await api('/api/properties?' + p);
    $('#grid').innerHTML = list.map(x => `<article class="pc" onclick="openProp(${x.id})" tabindex="0" role="button" aria-label="View ${esc(x.title)}" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();openProp(${x.id})}">
      <div class="pic" style="background-image:url('${PROPERTY_IMAGES[x.type] || PROPERTY_IMAGES.Room}')"><span class="pic-label">${esc(x.type)} · ${esc(x.city)}</span></div>
      <div class="pb"><div class="pb-top"><span class="stay-type">${esc(x.type)}</span><span class="rating">★ ${Number(x.rating) ? Number(x.rating).toFixed(1) : 'New'} <span class="m">(${x.reviews})</span></span></div>
      <h3>${esc(x.title)}</h3><div class="property-meta">${esc(x.city)} · Up to ${x.max_guests} guests</div>
      <div class="pb-bottom"><div class="price">${rs(x.price_per_night)} <small>/ night</small></div><span class="capacity">View stay ↗</span></div></div></article>`).join('')
      || '<div class="empty-state"><strong>No stays found just yet.</strong><p>Try another destination, date or filter to discover more places.</p></div>';
  } catch (x) {
    $('#grid').innerHTML = `<div class="empty-state"><strong>We couldn’t load stays.</strong><p>${esc(x.message)}. Please check that the StayEase server is running and try again.</p><button class="btn sm" onclick="search()">Try again</button></div>`;
  }
}
$('#fSearch').onsubmit = e => { e.preventDefault(); search(); };
['type', 'max', 'sort'].forEach(i => $('#' + i).onchange = search);
$('#fSearch').from.min = $('#fSearch').to.min = today;
$('#fSearch').from.addEventListener('change', () => { $('#fSearch').to.min = $('#fSearch').from.value || today; });

// ---------- property detail + booking ----------
async function openProp(id) {
  const d = await api('/api/properties/' + id), p = d.property, f = $('#fSearch');
  openModal(`<h2 style="margin-top:0">${esc(p.title)}</h2><div class="m">${esc(p.city)} · ${esc(p.type)} · Hosted by ${esc(p.host_name)} · ${stars(p.rating)} ${p.rating} (${p.reviews} reviews)</div>
  <div class="two"><div><p>${esc(p.description)}</p><div>${(p.amenities || '').split(',').filter(Boolean).map(a => `<span class="tag">${esc(a)}</span>`).join('')}</div>
  <h4>Already booked</h4><div class="m">${d.booked.length ? d.booked.map(b => `${esc(b.check_in)} → ${esc(b.check_out)}`).join('<br>') : 'Fully open!'}</div>
  <h4>Reviews</h4>${d.reviews.map(r => `<div class="card">${stars(r.rating)} <b>${esc(r.name)}</b><div class="m">${esc(r.comment)}</div></div>`).join('') || '<div class="m">No reviews yet.</div>'}</div>
  <div><div class="card"><div class="price" style="font-size:20px">${rs(p.price_per_night)} <span class="m">/ night</span></div>
  <form class="f" id="fBook"><div class="row"><input type="date" id="bIn" min="${today}" value="${f.from.value}"><input type="date" id="bOut" min="${today}" value="${f.to.value}"></div>
  <input type="number" id="bG" min="1" max="${p.max_guests}" value="${Math.min(f.guests.value || 1, p.max_guests)}" title="Guests (max ${p.max_guests})">
  <input id="bC" placeholder="Coupon (try WELCOME10)"><div id="qbox" class="m">Select dates to see the price</div>
  <button class="btn">Book now</button><div id="bMsg" class="err"></div></form></div></div></div>`);
  const upd = () => quoteNow(id);
  ['bIn', 'bOut', 'bC'].forEach(i => $('#' + i).onchange = upd); upd();
  $('#fBook').onsubmit = e => { e.preventDefault(); book(id); };
}
async function quoteNow(id) {
  if (!$('#bIn').value || !$('#bOut').value) return;
  try {
    const q = await api('/api/quote', 'POST', { property_id: id, from: $('#bIn').value, to: $('#bOut').value, coupon: $('#bC').value });
    $('#qbox').className = 'q'; $('#bMsg').textContent = '';
    $('#qbox').innerHTML = `<div><span>${q.nights} night(s) base</span><span>${rs(q.base)}</span></div>` +
      (q.weekend ? `<div><span>Weekend surcharge</span><span>+${rs(q.weekend)}</span></div>` : '') +
      (q.long_stay ? `<div><span>Long-stay discount (10%)</span><span>-${rs(q.long_stay)}</span></div>` : '') +
      (q.coupon ? `<div><span>Coupon</span><span>-${rs(q.coupon)}</span></div>` : '') +
      `<div class="t"><span>Total (all taxes included)</span><span>${rs(q.total)}</span></div>`;
  } catch (x) { $('#qbox').className = 'err'; $('#qbox').textContent = x.message; }
}
async function book(id) {
  if (!user) return authModal();
  try {
    const r = await api('/api/bookings', 'POST', { property_id: id, from: $('#bIn').value, to: $('#bOut').value, guests: $('#bG').value, coupon: $('#bC').value });
    openModal(`<h2>🎉 Booking confirmed!</h2><p>Booking #${r.booking_id} · Total paid: <b>${rs(r.total)}</b></p><button class="btn" onclick="closeModal();go('trips')">View my trips</button>`);
  } catch (x) { $('#bMsg').textContent = x.message; }
}

// ---------- my trips ----------
async function loadTrips() {
  if (!user) { $('#trips').innerHTML = '<p class="m">Please login to see your trips.</p>'; return authModal(); }
  const list = await api('/api/my/bookings');
  $('#trips').innerHTML = '<h2>My Trips</h2>' + (list.map(b => `<div class="card"><b>${esc(b.title)}</b>, ${esc(b.city)} <span class="tag ${b.state}">${b.state}</span>
    <div class="m">${esc(b.check_in)} → ${esc(b.check_out)} · ${b.guests} guest(s) · ${rs(b.total_price)}${b.state === 'Cancelled' ? ' · Refunded ' + rs(b.refund) : ''}</div>
    ${b.state === 'Confirmed' ? `<button class="btn red sm" onclick="cancelB(${b.id})">Cancel</button>` : ''}
    ${b.state === 'Completed' && !b.reviewed ? `<button class="btn out sm" onclick="reviewB(${b.id})">Write review</button>` : ''}</div>`).join('') || '<p class="m">No trips yet.</p>');
}
async function cancelB(id) {
  if (!confirm('Cancel booking? Refund: 100% if 7+ days before, 50% if 2-7 days, else 0%.')) return;
  try { const r = await api(`/api/bookings/${id}/cancel`, 'PUT'); alert(`Cancelled. Refund: ${rs(r.refund)} (${r.percent}%)`); loadTrips(); } catch (x) { alert(x.message); }
}
async function reviewB(id) {
  const rating = prompt('Rating (1-5):'); if (!rating) return;
  const comment = prompt('Your review:') || '';
  try { await api('/api/reviews', 'POST', { booking_id: id, rating, comment }); loadTrips(); } catch (x) { alert(x.message); }
}

// ---------- host dashboard ----------
async function loadHost() {
  if (!user) { $('#host').innerHTML = '<p class="m">Login as a host to manage listings.</p>'; return authModal(); }
  if (user.role !== 'host') { $('#host').innerHTML = '<p class="m">This section is only for host accounts. Register a new account as "host".</p>'; return; }
  const [props, bks] = await Promise.all([api('/api/host/properties'), api('/api/host/bookings')]);
  const rev = props.reduce((s, p) => s + Number(p.revenue), 0);
  $('#host').innerHTML = `<h2>Host Dashboard</h2><div class="stats"><div><b>${props.length}</b>Listings</div><div><b>${props.reduce((s, p) => s + p.bookings, 0)}</b>Bookings</div><div><b>${rs(rev)}</b>Revenue</div></div>
  <div class="card"><h4>Add a listing</h4><form class="f" id="fAdd"><div class="row"><input name="title" placeholder="Title" required><input name="city" placeholder="City" required></div>
  <div class="row"><select name="type"><option>Room</option><option>Apartment</option><option>Villa</option><option>Hostel</option></select><input name="price" type="number" placeholder="Price/night" required><input name="guests" type="number" placeholder="Max guests" required></div>
  <input name="amenities" placeholder="Amenities (comma separated)"><textarea name="description" placeholder="Description"></textarea><button class="btn">Add listing</button><div id="hMsg" class="err"></div></form></div>
  <div class="card"><h4>My listings</h4><table><tr><th>Title</th><th>City</th><th>Price</th><th>Bookings</th><th>Revenue</th></tr>${props.map(p => `<tr><td>${esc(p.title)}</td><td>${esc(p.city)}</td><td>${rs(p.price_per_night)}</td><td>${p.bookings}</td><td>${rs(p.revenue)}</td></tr>`).join('')}</table></div>
  <div class="card"><h4>Bookings received</h4><table><tr><th>Property</th><th>Guest</th><th>Dates</th><th>Total</th><th>Status</th></tr>${bks.map(b => `<tr><td>${esc(b.title)}</td><td>${esc(b.guest)}</td><td>${esc(b.check_in)} → ${esc(b.check_out)}</td><td>${rs(b.total_price)}</td><td><span class="tag ${b.status}">${b.status}</span></td></tr>`).join('')}</table></div>`;
  $('#fAdd').onsubmit = async e => {
    e.preventDefault();
    try { await api('/api/properties', 'POST', Object.fromEntries(new FormData(e.target))); loadHost(); search(); } catch (x) { $('#hMsg').textContent = x.message; }
  };
}

refreshAuth(); search();
