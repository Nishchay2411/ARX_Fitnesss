/* =====================================================
   ARX GYM MANAGER - API CLIENT & UTILITIES
   ===================================================== */

const API_BASE = 'http://localhost:8080/api';

// ---- TOKEN MANAGEMENT ----
const Auth = {
  getToken: () => localStorage.getItem('arx_token'),
  setToken: (t) => localStorage.setItem('arx_token', t),
  clearToken: () => localStorage.removeItem('arx_token'),
  getAdminName: () => localStorage.getItem('arx_admin_name') || 'Admin',
  setAdminName: (n) => localStorage.setItem('arx_admin_name', n),
  isLoggedIn: () => !!localStorage.getItem('arx_token'),
  logout() {
    this.clearToken();
    localStorage.removeItem('arx_admin_name');
    localStorage.removeItem('arx_admin_email');
    window.location.href = 'login.html';
  }
};

// ---- API CLIENT ----
const API = {
  async request(method, path, body = null) {
    const headers = { 'Content-Type': 'application/json' };
    if (Auth.getToken()) headers['Authorization'] = 'Bearer ' + Auth.getToken();

    const opts = { method, headers };
    if (body) opts.body = JSON.stringify(body);

    const resp = await fetch(API_BASE + path, opts);

    if (resp.status === 401) {
      Auth.logout();
      return;
    }

    const json = await resp.json().catch(() => ({ success: false, message: 'Server error' }));
    if (!resp.ok && !json.success) {
      throw new Error(json.message || 'Request failed');
    }
    return json;
  },

  get: (path) => API.request('GET', path),
  post: (path, body) => API.request('POST', path, body),
  put: (path, body) => API.request('PUT', path, body),
  patch: (path, body) => API.request('PATCH', path, body),
  delete: (path) => API.request('DELETE', path),

  async download(path) {
    const resp = await fetch(API_BASE + path, {
      headers: { 'Authorization': 'Bearer ' + Auth.getToken() }
    });
    if (!resp.ok) throw new Error('Download failed');
    return resp;
  }
};

// ---- TOAST NOTIFICATIONS ----
const Toast = {
  container: null,

  init() {
    if (!this.container) {
      this.container = document.createElement('div');
      this.container.className = 'toast-container';
      document.body.appendChild(this.container);
    }
  },

  show(message, type = 'info', duration = 4000) {
    this.init();
    const icons = { success: '✓', error: '✕', warning: '⚠', info: 'ℹ' };
    const toast = document.createElement('div');
    toast.className = `toast ${type}`;
    toast.innerHTML = `<span>${icons[type] || '•'}</span><span></span>`;
    toast.lastChild.textContent = message;
    this.container.appendChild(toast);
    setTimeout(() => {
      toast.classList.add('out');
      setTimeout(() => toast.remove(), 300);
    }, duration);
  },

  success: (msg) => Toast.show(msg, 'success'),
  error: (msg) => Toast.show(msg, 'error', 5000),
  warning: (msg) => Toast.show(msg, 'warning'),
  info: (msg) => Toast.show(msg, 'info')
};

// ---- CONFIRM DIALOG ----
function showConfirm(message, onConfirm, title = 'Confirm Action') {
  let overlay = document.getElementById('confirm-overlay');
  if (!overlay) {
    overlay = document.createElement('div');
    overlay.id = 'confirm-overlay';
    overlay.className = 'modal-overlay';
    overlay.innerHTML = `
      <div class="modal" style="max-width:420px">
        <div class="modal-header">
          <h3 class="modal-title" id="confirm-title"></h3>
        </div>
        <p id="confirm-msg" style="color:var(--text-secondary);margin-bottom:8px"></p>
        <div class="modal-footer">
          <button class="btn btn-secondary" id="confirm-cancel">Cancel</button>
          <button class="btn btn-danger" id="confirm-ok">Confirm</button>
        </div>
      </div>`;
    document.body.appendChild(overlay);
  }
  document.getElementById('confirm-title').textContent = title;
  document.getElementById('confirm-msg').textContent = message;
  overlay.classList.add('open');

  const cancel = () => { overlay.classList.remove('open'); };
  document.getElementById('confirm-cancel').onclick = cancel;
  overlay.onclick = (e) => { if (e.target === overlay) cancel(); };
  document.getElementById('confirm-ok').onclick = () => {
    cancel();
    onConfirm();
  };
}

// ---- DATE FORMATTING (DD/MM/YYYY) ----
function esc(v) {
  return String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
// Safe JS string literal for use inside an inline onclick="" attribute
function jsArg(v) { return esc(JSON.stringify(String(v ?? ''))); }

// Parse yyyy-mm-dd as a local date (new Date('2026-01-05') is UTC and can show the previous day)
function parseLocalDate(str) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(str));
  return m ? new Date(+m[1], +m[2] - 1, +m[3]) : new Date(str);
}

function formatDate(dateStr) {
  if (!dateStr) return '—';
  const d = parseLocalDate(dateStr);
  if (isNaN(d.getTime())) return dateStr;
  return d.toLocaleDateString('en-IN', { day: '2-digit', month: '2-digit', year: 'numeric' });
}

function formatDateTime(dateStr) {
  if (!dateStr) return '—';
  const d = new Date(dateStr);
  return d.toLocaleString('en-IN', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' });
}

function todayISO() {
  const d = new Date();
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}

// ---- CURRENCY ----
function formatCurrency(amount) {
  if (amount == null) return '₹0';
  return '₹' + Number(amount).toLocaleString('en-IN', { minimumFractionDigits: 0, maximumFractionDigits: 2 });
}

// ---- MEMBERSHIP STATUS BADGE ----
function statusBadge(status) {
  const map = {
    'Active':        'badge-active',
    'Expiring Soon': 'badge-expiring',
    'Expired':       'badge-expired',
    'Frozen':        'badge-frozen',
    'Cancelled':     'badge-cancelled',
  };
  const cls = map[status] || 'badge-gold';
  return `<span class="badge ${cls}">${esc(status)}</span>`;
}

// ---- LOADING ----
const Loader = {
  el: null,
  show() {
    if (!this.el) {
      this.el = document.createElement('div');
      this.el.className = 'loading-overlay';
      this.el.innerHTML = '<div class="spinner" style="width:40px;height:40px;border-width:3px"></div>';
      document.body.appendChild(this.el);
    }
    this.el.classList.add('active');
  },
  hide() { if (this.el) this.el.classList.remove('active'); }
};

// ---- AUTH GUARD ----
function requireAuth() {
  if (!Auth.isLoggedIn()) {
    window.location.href = 'login.html';
    return false;
  }
  return true;
}

// ---- SIDEBAR ACTIVE STATE ----
function setActiveNav() {
  const page = window.location.pathname.split('/').pop();
  document.querySelectorAll('.nav-item').forEach(el => {
    el.classList.toggle('active', el.dataset.page === page);
  });
}

// ---- LOAD NOTIFICATION COUNT ----
async function loadNotificationCount() {
  try {
    const res = await API.get('/notifications/unread-count');
    const badge = document.getElementById('notif-badge');
    if (badge) {
      if (res.count > 0) {
        badge.textContent = res.count > 99 ? '99+' : res.count;
        badge.style.display = '';
      } else {
        badge.style.display = 'none';
      }
    }
  } catch (e) { /* ignore */ }
}

// ---- ADMIN NAME IN TOPBAR ----
function setAdminInfo() {
  const el = document.getElementById('admin-name-display');
  if (el) el.textContent = Auth.getAdminName();
}

// ---- MODAL HELPERS ----
function openModal(id) {
  document.getElementById(id)?.classList.add('open');
}
function closeModal(id) {
  document.getElementById(id)?.classList.remove('open');
}
function setupModalClose(id) {
  const overlay = document.getElementById(id);
  if (!overlay) return;
  overlay.addEventListener('click', (e) => {
    if (e.target === overlay) closeModal(id);
  });
  overlay.querySelectorAll('[data-close]').forEach(el => {
    el.addEventListener('click', () => closeModal(id));
  });
}

// ---- INLINE ALERT ----
function showAlert(containerId, message, type = 'error') {
  const el = document.getElementById(containerId);
  if (!el) return;
  el.innerHTML = `<div class="alert alert-${type}">${esc(message)}</div>`;
}
function clearAlert(containerId) {
  const el = document.getElementById(containerId);
  if (el) el.innerHTML = '';
}

// ---- GLOBAL SHARED SIDEBAR HTML ----
function renderSidebar(activePage) {
  const navItems = [
    { section: 'Dashboard' },
    { page: 'dashboard.html', icon: '⊞', label: 'Dashboard Overview' },

    { section: 'Members' },
    { page: 'members.html', icon: '👥', label: 'All Members' },
    { page: 'add-member.html', icon: '➕', label: 'Add Member' },
    { page: 'members.html?status=expired', icon: '⏰', label: 'Expired Members', page2: 'expired' },
    { page: 'members.html?status=cancelled', icon: '🚫', label: 'Cancelled Members', page2: 'cancelled' },

    { section: 'Memberships' },
    { page: 'memberships.html', icon: '🎫', label: 'Membership Plans' },
    { page: 'renewals.html', icon: '🔄', label: 'Renewals' },

    { section: 'Finance' },
    { page: 'payments.html', icon: '💳', label: 'Payments' },
    { page: 'expenses.html', icon: '📊', label: 'Expenses' },
    { page: 'reports.html', icon: '📄', label: 'Financial Reports' },

    { section: 'System' },
    { page: 'notifications.html', icon: '🔔', label: 'Notifications' },
    { page: 'activity-logs.html', icon: '📋', label: 'Activity Logs' },
    { page: 'admin-management.html', icon: '👤', label: 'Admin Management' },
    { page: 'settings.html', icon: '⚙', label: 'Settings' },
    { page: 'backup.html', icon: '💾', label: 'Database Backup' },
  ];

  let html = `
    <div class="sidebar-brand">
      <span class="brand-name">ARX</span>
      <span class="brand-subtitle">Gym Manager</span>
    </div>
    <nav class="sidebar-nav">`;

  for (const item of navItems) {
    if (item.section) {
      html += `<div class="nav-section-label">${item.section}</div>`;
    } else {
      const isActive = activePage === item.page || activePage === item.page2;
      html += `<a class="nav-item ${isActive ? 'active' : ''}" href="${item.page}" data-page="${item.page}">
        <span>${item.icon}</span>
        <span>${item.label}</span>
      </a>`;
    }
  }
  html += `</nav>
    <div class="sidebar-footer">
      <button class="logout-btn" onclick="Auth.logout()">
        <span>🚪</span> <span>Logout</span>
      </button>
    </div>`;
  return html;
}

// ---- TOPBAR HTML ----
function renderTopbar(title) {
  return `
    <div class="topbar-left">
      <span class="topbar-title">${title}</span>
    </div>
    <div class="topbar-right">
      <a href="notifications.html">
        <button class="notification-btn" title="Notifications">
          🔔
          <span class="notification-badge" id="notif-badge" style="display:none">0</span>
        </button>
      </a>
      <div class="admin-chip">
        <span>👤</span>
        <span class="admin-chip-name" id="admin-name-display">Admin</span>
      </div>
    </div>`;
}

// ---- INIT PAGE ----
function initPage(title, activePage) {
  if (!requireAuth()) return;

  const sidebarEl = document.getElementById('sidebar');
  if (sidebarEl) sidebarEl.innerHTML = renderSidebar(activePage);

  const topbarEl = document.getElementById('topbar');
  if (topbarEl) topbarEl.innerHTML = renderTopbar(title);

  document.title = title + ' — ARX Gym Manager';
  setAdminInfo();
  loadNotificationCount();
}

// Apply theme
(function applyTheme() {
  const theme = localStorage.getItem('arx_theme') || 'dark';
  document.documentElement.setAttribute('data-theme', theme);
})();

