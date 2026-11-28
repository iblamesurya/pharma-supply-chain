const API_BASE = window.API_BASE || 'http://localhost:8080';

const ORDER_STATUSES = [
  'PENDING',
  'CONFIRMED',
  'PROCESSING',
  'SHIPPED',
  'DELIVERED',
  'CANCELLED'
];

const state = {
  medicines: [],
  cart: [],
  user: JSON.parse(sessionStorage.getItem('user') || 'null'),
  activeMedicine: null
};

const $ = (selector) => document.querySelector(selector);

function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, (character) => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;'
  }[character]));
}

function formatMoney(value) {
  return `$${Number(value || 0).toFixed(2)}`;
}

function authHeaders() {
  return state.user?.token
    ? { Authorization: `Bearer ${state.user.token}` }
    : {};
}

async function apiRequest(path, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      ...authHeaders(),
      ...(options.headers || {})
    }
  });

  if (response.status === 401) {
    logout(false);
    throw new Error('Please sign in to continue.');
  }

  const text = await response.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }

  if (!response.ok) {
    throw new Error(data?.message || `Request failed (${response.status})`);
  }
  return data;
}

function showToast(text, isError = false) {
  const node = $('#toast');
  node.textContent = text;
  node.className = `toast visible${isError ? ' error' : ''}`;
  window.setTimeout(() => {
    node.className = 'toast';
  }, 3600);
}

function setView(view) {
  document.querySelectorAll('[data-page]').forEach((page) => {
    page.hidden = page.dataset.page !== view;
  });

  if (view === 'dashboard') {
    loadProfile();
    loadOrders();
  }
  if (view === 'admin') {
    loadAdminMedicines();
    loadAdminOrders();
    loadAdminUsers();
  }

  $('#hero').hidden = view !== 'catalog';
  window.scrollTo({ top: 0, behavior: 'smooth' });
}

function updateAuthUi() {
  const signedIn = Boolean(state.user?.token);

  document.querySelectorAll('[data-auth-only]').forEach((node) => {
    node.hidden = !signedIn;
  });
  document.querySelectorAll('[data-admin-only]').forEach((node) => {
    node.hidden = !signedIn || state.user.role !== 'ADMIN';
  });

  $('#auth-open').hidden = signedIn;
  $('#account-summary').textContent = signedIn
    ? `${state.user.email} · Your profile, orders, and fulfillment status.`
    : '';
  $('#account-role').textContent = state.user?.role || 'CUSTOMER';
}

function renderCatalog() {
  const term = $('#search').value.trim().toLowerCase();
  const category = $('#category').value;
  const sort = $('#sort').value;

  const items = state.medicines.filter((medicine) => {
    const matchesTerm = !term || [
      medicine.name,
      medicine.description,
      medicine.category,
      medicine.manufacturer
    ].some((field) => String(field || '').toLowerCase().includes(term));

    const matchesCategory = !category || medicine.category === category;
    return matchesTerm && matchesCategory;
  });

  if (sort === 'price-low') {
    items.sort((a, b) => a.price - b.price);
  } else if (sort === 'price-high') {
    items.sort((a, b) => b.price - a.price);
  } else if (sort === 'stock') {
    items.sort((a, b) => b.stock - a.stock);
  }

  $('#catalog-empty').hidden = items.length > 0;
  $('#catalog').innerHTML = items.map((medicine) => `
    <article class="product-card">
      <button class="product-image" data-detail="${medicine.id}" aria-label="View ${escapeHtml(medicine.name)}">
        <span>${escapeHtml((medicine.category || 'Rx').slice(0, 2).toUpperCase())}</span>
      </button>
      <div class="product-content">
        <p class="card-kicker">${escapeHtml(medicine.category || 'Medicine')}</p>
        <h3>${escapeHtml(medicine.name)}</h3>
        <p class="product-description">${escapeHtml(medicine.description || 'Reliable pharmacy care.')}</p>
        <div class="product-footer">
          <strong>${formatMoney(medicine.price)}</strong>
          <span class="stock ${medicine.stock > 0 ? '' : 'out'}">
            ${medicine.stock > 0 ? `${medicine.stock} in stock` : 'Out of stock'}
          </span>
        </div>
        <button class="button button-small" data-add="${medicine.id}" ${medicine.stock < 1 ? 'disabled' : ''}>
          Add to cart
        </button>
      </div>
    </article>
  `).join('');
}

async function loadMedicines() {
  try {
    state.medicines = await apiRequest('/medicines');
    const categories = [...new Set(state.medicines.map((m) => m.category).filter(Boolean))].sort();
    $('#category').innerHTML = '<option value="">All categories</option>'
      + categories.map((c) => `<option value="${escapeHtml(c)}">${escapeHtml(c)}</option>`).join('');
    renderCatalog();
  } catch (error) {
    $('#catalog').innerHTML = '';
    $('#catalog-empty').hidden = false;
    showToast(error.message, true);
  }
}

function openAuth(tab = 'login') {
  $('#auth-modal').hidden = false;
  switchAuthTab(tab);
}

function switchAuthTab(tab) {
  document.querySelectorAll('[data-auth-tab]').forEach((button) => {
    button.classList.toggle('active', button.dataset.authTab === tab);
  });
  $('#login-form').hidden = tab !== 'login';
  $('#register-form').hidden = tab !== 'register';
  $('#auth-title').textContent = tab === 'login' ? 'Welcome back.' : 'Start with confidence.';
  $('#auth-message').textContent = '';
}

function closeModal(id) {
  $(`#${id}`).hidden = true;
}

function openDetail(id) {
  const medicine = state.medicines.find((item) => item.id === Number(id));
  if (!medicine) {
    return;
  }

  state.activeMedicine = medicine;
  $('#detail-category').textContent = medicine.category || 'Medicine';
  $('#detail-title').textContent = medicine.name;
  $('#detail-description').textContent = medicine.description || 'Reliable pharmacy care.';
  $('#detail-manufacturer').textContent = `By ${medicine.manufacturer || 'Apothecary Express'}`;
  $('#detail-prescription').textContent = medicine.prescriptionRequired
    ? 'Prescription required'
    : 'No prescription required';
  $('#detail-price').textContent = formatMoney(medicine.price);
  $('#detail-quantity').max = medicine.stock;
  $('#detail-quantity').value = 1;
  $('#detail-add').disabled = medicine.stock < 1;
  $('#detail-modal').hidden = false;
}

function addToCart(id, quantity = 1) {
  const medicine = state.medicines.find((item) => item.id === Number(id));
  if (!medicine || medicine.stock < 1) {
    return;
  }

  const existing = state.cart.find((item) => item.medicine.id === medicine.id);
  const nextQty = Math.min(medicine.stock, (existing?.quantity || 0) + Number(quantity));
  if (existing) {
    existing.quantity = nextQty;
  } else {
    state.cart.push({ medicine, quantity: nextQty });
  }

  renderCart();
  showToast(`${medicine.name} added to cart.`);
}

function renderCart() {
  const count = state.cart.reduce((sum, item) => sum + item.quantity, 0);
  const total = state.cart.reduce((sum, item) => sum + item.medicine.price * item.quantity, 0);

  $('#cart-count').textContent = count;
  $('#cart-total').textContent = formatMoney(total);
  $('#checkout').disabled = !state.cart.length;

  $('#cart-items').innerHTML = state.cart.length
    ? state.cart.map((item) => `
      <div class="cart-item">
        <div>
          <strong>${escapeHtml(item.medicine.name)}</strong>
          <span>${formatMoney(item.medicine.price)} · ${item.quantity}</span>
        </div>
        <div class="cart-controls">
          <button data-cart-minus="${item.medicine.id}" aria-label="Decrease quantity">−</button>
          <button data-cart-plus="${item.medicine.id}" aria-label="Increase quantity">+</button>
          <button data-cart-remove="${item.medicine.id}" aria-label="Remove item">×</button>
        </div>
      </div>
    `).join('')
    : '<p class="empty-state">Your cart is waiting for something good.</p>';
}

async function loadProfile() {
  if (!state.user) {
    return;
  }
  try {
    const profile = await apiRequest('/auth/me');
    $('#profile-name').value = profile.name || '';
    $('#profile-email').value = profile.email || '';
    $('#profile-password').value = '';
    $('#account-role').textContent = profile.role || 'CUSTOMER';
    $('#account-summary').textContent = `${profile.email} · Your profile, orders, and fulfillment status.`;
  } catch (error) {
    showToast(error.message, true);
  }
}

async function loadOrders() {
  if (!state.user) {
    return openAuth();
  }

  try {
    const orders = await apiRequest('/orders/my');
    $('#order-count').textContent = orders.length;
    $('#latest-status').textContent = orders[0]?.status || '—';
    $('#order-list').innerHTML = orders.length
      ? orders.map((order) => {
        const cancellable = order.status === 'PENDING' || order.status === 'CONFIRMED';
        return `
          <article class="order-row">
            <div>
              <strong>Order #${Number(order.id)}</strong>
              <span>${new Date(order.orderDate || Date.now()).toLocaleDateString()}</span>
            </div>
            <div>
              <span>Medicine #${Number(order.medicineId)} · Qty ${Number(order.quantity)}</span>
              <strong>${escapeHtml(order.status)}</strong>
            </div>
            <div class="row-actions">
              <b>${formatMoney(order.totalPrice)}</b>
              ${cancellable
                ? `<button class="text-button danger" data-cancel-order="${order.id}">Cancel</button>`
                : ''}
            </div>
          </article>
        `;
      }).join('')
      : '<p class="empty-state">No orders yet. Your next order will appear here.</p>';
  } catch (error) {
    showToast(error.message, true);
  }
}

async function loadAdminMedicines() {
  try {
    const medicines = await apiRequest('/medicines');
    $('#admin-medicines').innerHTML = medicines.map((medicine) => `
      <div class="admin-row">
        <div>
          <strong>${escapeHtml(medicine.name)}</strong>
          <span>${escapeHtml(medicine.category)} · ${medicine.stock} in stock · ${formatMoney(medicine.price)}</span>
        </div>
        <div class="row-actions">
          <button class="text-button" data-edit="${medicine.id}">Edit</button>
          <button class="text-button danger" data-delete="${medicine.id}">Delete</button>
        </div>
      </div>
    `).join('');
  } catch (error) {
    showToast(error.message, true);
  }
}

async function loadAdminOrders() {
  try {
    const orders = await apiRequest('/orders');
    $('#admin-orders').innerHTML = orders.length
      ? orders.map((order) => `
        <article class="order-row">
          <div>
            <strong>Order #${Number(order.id)}</strong>
            <span>Customer #${Number(order.userId)}</span>
          </div>
          <div>
            <span>Medicine #${Number(order.medicineId)} · Qty ${Number(order.quantity)} · ${formatMoney(order.totalPrice)}</span>
            <strong>${escapeHtml(order.status)}</strong>
          </div>
          <div class="row-actions">
            <select class="inline-select" data-order-status="${order.id}" aria-label="Status for order ${order.id}">
              ${ORDER_STATUSES.map((status) => `
                <option value="${status}" ${order.status === status ? 'selected' : ''}>${status}</option>
              `).join('')}
            </select>
            <button class="text-button" data-save-order="${order.id}">Update</button>
            <button class="text-button danger" data-delete-order="${order.id}">Delete</button>
          </div>
        </article>
      `).join('')
      : '<p class="empty-state">No orders to monitor.</p>';
  } catch (error) {
    showToast(error.message, true);
  }
}

async function loadAdminUsers() {
  try {
    const users = await apiRequest('/users');
    $('#admin-users').innerHTML = users.length
      ? users.map((user) => `
        <div class="admin-row">
          <div>
            <strong>${escapeHtml(user.name)}</strong>
            <span>${escapeHtml(user.email)} · ${escapeHtml(user.role)}</span>
          </div>
          <div>
            <span>User #${Number(user.id)}</span>
          </div>
          <div class="row-actions">
            <button class="text-button danger" data-delete-user="${user.id}" ${user.id === state.user?.userId ? 'disabled' : ''}>
              Delete
            </button>
          </div>
        </div>
      `).join('')
      : '<p class="empty-state">No users found.</p>';
  } catch (error) {
    showToast(error.message, true);
  }
}

function logout(showMessage = true) {
  sessionStorage.clear();
  state.user = null;
  state.cart = [];
  updateAuthUi();
  setView('catalog');
  renderCart();
  if (showMessage) {
    showToast('You have been signed out.');
  }
}

async function submitOrder() {
  if (!state.user) {
    return openAuth();
  }

  const message = $('#cart-message');
  message.textContent = '';

  try {
    const orders = [];
    for (const item of state.cart) {
      const order = await apiRequest('/orders', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          medicineId: item.medicine.id,
          quantity: item.quantity
        })
      });
      orders.push(order);
    }

    state.cart = [];
    renderCart();
    closeCart();
    await loadMedicines();
    showToast(`Order #${orders[0]?.id || ''} confirmed.`);
    setView('dashboard');
  } catch (error) {
    message.textContent = error.message;
    showToast(error.message, true);
  }
}

async function cancelOrder(id) {
  try {
    await apiRequest(`/orders/${id}/cancel`, { method: 'PUT' });
    await loadMedicines();
    await loadOrders();
    showToast(`Order #${id} cancelled.`);
  } catch (error) {
    showToast(error.message, true);
  }
}

async function updateOrderStatus(id) {
  const select = document.querySelector(`[data-order-status="${id}"]`);
  if (!select) {
    return;
  }
  try {
    await apiRequest(`/orders/${id}/status`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status: select.value })
    });
    await loadMedicines();
    await loadAdminOrders();
    showToast(`Order #${id} updated to ${select.value}.`);
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteOrder(id) {
  if (!window.confirm(`Delete order #${id}?`)) {
    return;
  }
  try {
    await apiRequest(`/orders/${id}`, { method: 'DELETE' });
    await loadMedicines();
    await loadAdminOrders();
    showToast(`Order #${id} deleted.`);
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteUser(id) {
  if (!window.confirm(`Delete user #${id}?`)) {
    return;
  }
  try {
    await apiRequest(`/users/${id}`, { method: 'DELETE' });
    await loadAdminUsers();
    showToast(`User #${id} deleted.`);
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteMedicine(id) {
  if (!window.confirm('Remove this medicine from the catalog?')) {
    return;
  }
  try {
    await apiRequest(`/medicines/${id}`, { method: 'DELETE' });
    await loadMedicines();
    await loadAdminMedicines();
    showToast('Medicine removed.');
  } catch (error) {
    showToast(error.message, true);
  }
}

function resetMedicineForm() {
  $('#medicine-form').reset();
  $('#edit-id').value = '';
  $('#medicine-save').textContent = 'Add medicine';
  $('#medicine-cancel').hidden = true;
}

function closeCart() {
  $('#cart-drawer').classList.remove('open');
  $('#cart-drawer').setAttribute('aria-hidden', 'true');
}

document.addEventListener('click', (event) => {
  const target = event.target.closest('button');
  if (!target) {
    return;
  }

  if (target.dataset.view) {
    if (target.dataset.view !== 'catalog' && !state.user) {
      return openAuth();
    }
    setView(target.dataset.view);
  }
  if (target.dataset.detail) {
    openDetail(target.dataset.detail);
  }
  if (target.dataset.add) {
    addToCart(target.dataset.add);
  }
  if (target.dataset.authTab) {
    switchAuthTab(target.dataset.authTab);
  }
  if (target.dataset.close) {
    closeModal(target.dataset.close);
  }
  if (target.dataset.cartRemove) {
    state.cart = state.cart.filter((item) => item.medicine.id !== Number(target.dataset.cartRemove));
    renderCart();
  }
  if (target.dataset.cartMinus || target.dataset.cartPlus) {
    const id = Number(target.dataset.cartMinus || target.dataset.cartPlus);
    const item = state.cart.find((entry) => entry.medicine.id === id);
    if (item) {
      const delta = target.dataset.cartPlus ? 1 : -1;
      item.quantity = Math.max(0, Math.min(item.medicine.stock, item.quantity + delta));
    }
    state.cart = state.cart.filter((entry) => entry.quantity > 0);
    renderCart();
  }
  if (target.dataset.edit) {
    const medicine = state.medicines.find((item) => item.id === Number(target.dataset.edit));
    if (medicine) {
      $('#edit-id').value = medicine.id;
      $('#medicine-name').value = medicine.name;
      $('#medicine-category').value = medicine.category;
      $('#medicine-manufacturer').value = medicine.manufacturer;
      $('#medicine-price').value = medicine.price;
      $('#medicine-stock').value = medicine.stock;
      $('#medicine-description').value = medicine.description || '';
      $('#medicine-prescription').checked = medicine.prescriptionRequired;
      $('#medicine-save').textContent = 'Save changes';
      $('#medicine-cancel').hidden = false;
    }
  }
  if (target.dataset.delete) {
    deleteMedicine(target.dataset.delete);
  }
  if (target.dataset.cancelOrder) {
    cancelOrder(target.dataset.cancelOrder);
  }
  if (target.dataset.saveOrder) {
    updateOrderStatus(target.dataset.saveOrder);
  }
  if (target.dataset.deleteOrder) {
    deleteOrder(target.dataset.deleteOrder);
  }
  if (target.dataset.deleteUser) {
    deleteUser(target.dataset.deleteUser);
  }
});

$('#auth-open').addEventListener('click', () => openAuth());
$('#hero-signin').addEventListener('click', () => openAuth());
$('#cart-open').addEventListener('click', () => {
  $('#cart-drawer').classList.add('open');
  $('#cart-drawer').setAttribute('aria-hidden', 'false');
});
$('#cart-close').addEventListener('click', closeCart);
$('#checkout').addEventListener('click', submitOrder);
$('#logout').addEventListener('click', () => logout());
$('#refresh-orders').addEventListener('click', loadOrders);
$('#refresh-admin-orders').addEventListener('click', loadAdminOrders);
$('#refresh-admin-users').addEventListener('click', loadAdminUsers);
$('#search').addEventListener('input', renderCatalog);
$('#category').addEventListener('change', renderCatalog);
$('#sort').addEventListener('change', renderCatalog);
$('#medicine-cancel').addEventListener('click', resetMedicineForm);

$('#detail-add').addEventListener('click', () => {
  addToCart(state.activeMedicine.id, $('#detail-quantity').value);
  closeModal('detail-modal');
});

$('#login-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const message = $('#auth-message');
  try {
    const data = await apiRequest('/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: $('#email').value,
        password: $('#password').value
      })
    });
    state.user = data;
    sessionStorage.setItem('user', JSON.stringify(data));
    updateAuthUi();
    closeModal('auth-modal');
    showToast(`Signed in as ${data.email}.`);
  } catch (error) {
    message.textContent = error.message;
  }
});

$('#register-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const message = $('#auth-message');
  try {
    const data = await apiRequest('/auth/register', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        name: $('#register-name').value,
        email: $('#register-email').value,
        password: $('#register-password').value
      })
    });
    message.textContent = `Account created for ${data.email}.`;
    switchAuthTab('login');
    $('#email').value = data.email;
  } catch (error) {
    message.textContent = error.message;
  }
});

$('#profile-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  try {
    const updated = await apiRequest('/auth/me', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        name: $('#profile-name').value,
        email: $('#profile-email').value,
        password: $('#profile-password').value || null
      })
    });
    state.user = { ...state.user, name: updated.name, email: updated.email };
    sessionStorage.setItem('user', JSON.stringify(state.user));
    updateAuthUi();
    $('#profile-password').value = '';
    showToast('Profile updated.');
  } catch (error) {
    showToast(error.message, true);
  }
});

$('#medicine-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const id = $('#edit-id').value;
  const body = {
    name: $('#medicine-name').value,
    description: $('#medicine-description').value,
    category: $('#medicine-category').value,
    price: Number($('#medicine-price').value),
    stock: Number($('#medicine-stock').value),
    prescriptionRequired: $('#medicine-prescription').checked,
    manufacturer: $('#medicine-manufacturer').value
  };

  try {
    await apiRequest(id ? `/medicines/${id}` : '/medicines', {
      method: id ? 'PUT' : 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    resetMedicineForm();
    await loadMedicines();
    await loadAdminMedicines();
    showToast(id ? 'Medicine updated.' : 'Medicine added.');
  } catch (error) {
    showToast(error.message, true);
  }
});

updateAuthUi();
renderCart();
loadMedicines();
