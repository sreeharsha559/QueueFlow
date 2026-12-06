/**
 * Staff dashboard — polls /api/staff/dashboard-data every 3s and renders
 * counters, current tokens, service queues and action buttons.
 * All actions go through the backend; other users' dashboards update
 * via their own polling.
 */
document.addEventListener('DOMContentLoaded', () => {
    const counterCards = document.getElementById('counterCards');
    const actingSelect = document.getElementById('actingCounter');
    const serviceTabs = document.getElementById('serviceTabs');
    const queueBody = document.getElementById('queueBody');
    const callNextBtn = document.getElementById('callNextBtn');
    const orgName = document.getElementById('orgName');
    const orgLocation = document.getElementById('orgLocation');

    let data = null;
    let activeServiceId = null;
    let poller = null;

    const esc = QF.escapeHtml;

    function waitedLabel(t) {
        if (!t.createdAt) return '—';
        const mins = Math.max(0, Math.floor((Date.now() - new Date(t.createdAt)) / 60000));
        return mins < 60 ? mins + 'm' : Math.floor(mins / 60) + 'h ' + (mins % 60) + 'm';
    }

    function renderCounters() {
        const counters = data.counters || [];
        if (!counters.length) {
            counterCards.innerHTML = '<div class="col-12"><div class="empty-state"><i class="bi bi-pc-display"></i>No counters assigned to you.</div></div>';
            actingSelect.innerHTML = '';
            return;
        }
        actingSelect.innerHTML = counters.map(c =>
            `<option value="${c.id}">${esc(c.counterNumber)} — ${esc(c.name)}</option>`).join('');
        if (!actingSelect.value) actingSelect.value = counters[0].id;

        counterCards.innerHTML = counters.map(c => {
            const cur = c.currentToken;
            return `
            <div class="col-md-6 col-xl-4">
                <div class="card card-qf h-100">
                    <div class="card-body">
                        <div class="d-flex justify-content-between align-items-start mb-2">
                            <div>
                                <div class="fw-bold">${esc(c.name)}</div>
                                <div class="text-muted small">Counter ${esc(c.counterNumber)}</div>
                            </div>
                            <div>${QF.statusBadge(c.status)}</div>
                        </div>
                        ${cur ? `
                        <div class="border rounded p-2 mb-2 bg-light">
                            <div class="d-flex justify-content-between align-items-center">
                                <span class="token-number" style="font-size:1.6rem">${esc(cur.tokenNumber)}</span>
                                ${QF.statusBadge(cur.status)}
                            </div>
                            <div class="small text-muted">${esc(cur.serviceName)} · ${esc(cur.userName || '')}</div>
                            <div class="d-flex gap-1 mt-2 flex-wrap">
                                ${cur.status === 'CALLED' ? `<button class="btn btn-sm btn-success act-btn" data-act="start" data-id="${cur.id}">START</button>` : ''}
                                ${cur.status === 'SERVING' ? `<button class="btn btn-sm btn-primary act-btn" data-act="complete" data-id="${cur.id}">COMPLETE</button>` : ''}
                                <button class="btn btn-sm btn-outline-danger act-btn" data-act="skip" data-id="${cur.id}">SKIP</button>
                            </div>
                        </div>` : `
                        <div class="text-muted small mb-2">No active token</div>`}
                        <div class="d-flex gap-1">
                            <button class="btn btn-sm ${c.status === 'OFFLINE' ? 'btn-outline-success' : 'btn-outline-secondary'} ctr-status-btn"
                                    data-id="${c.id}" data-status="${c.status === 'OFFLINE' ? 'AVAILABLE' : 'OFFLINE'}">
                                ${c.status === 'OFFLINE' ? 'SET AVAILABLE' : 'SET OFFLINE'}
                            </button>
                        </div>
                    </div>
                </div>
            </div>`;
        }).join('');
    }

    function renderQueues() {
        const services = data.services || [];
        if (!services.length) {
            serviceTabs.innerHTML = '';
            queueBody.innerHTML = '<tr><td colspan="7" class="text-center text-muted py-4">No services</td></tr>';
            return;
        }
        if (!activeServiceId || !services.some(s => s.id === activeServiceId)) {
            activeServiceId = services[0].id;
        }
        serviceTabs.innerHTML = services.map(s => {
            const q = (data.queues || {})[String(s.id)] || [];
            return `<li class="nav-item">
                <button class="nav-link ${s.id === activeServiceId ? 'active' : ''}" data-svc="${s.id}">
                    ${esc(s.name)} <span class="badge bg-secondary">${q.length}</span>
                </button></li>`;
        }).join('');
        serviceTabs.querySelectorAll('[data-svc]').forEach(b =>
            b.addEventListener('click', () => { activeServiceId = Number(b.dataset.svc); renderQueues(); }));

        const queue = (data.queues || {})[String(activeServiceId)] || [];
        if (!queue.length) {
            queueBody.innerHTML = '<tr><td colspan="7" class="text-center text-muted py-4">Queue is empty</td></tr>';
        } else {
            queueBody.innerHTML = queue.map((t, i) => `
                <tr>
                    <td><span class="pos-pill">${i + 1}</span></td>
                    <td class="fw-bold">${esc(t.tokenNumber)}</td>
                    <td>${esc(t.userName || '')}</td>
                    <td>${esc(t.serviceName)}</td>
                    <td>${QF.priorityBadge(t.priority)}</td>
                    <td class="text-muted small">${waitedLabel(t)}</td>
                    <td class="text-end">
                        <button class="btn btn-sm btn-qf call-btn" data-id="${t.id}">CALL</button>
                    </td>
                </tr>`).join('');
            queueBody.querySelectorAll('.call-btn').forEach(b =>
                b.addEventListener('click', () => callSpecific(b.dataset.id)));
        }
    }

    function render() {
        if (!data) return;
        if (data.organization) {
            orgName.textContent = data.organization.name;
            orgLocation.textContent = data.organization.location ? '— ' + data.organization.location : '';
        }
        renderCounters();
        renderQueues();
    }

    async function refresh() {
        try {
            const res = await QF.api('/api/staff/dashboard-data');
            data = res.data;
            render();
        } catch (e) { console.warn('staff poll', e); }
    }

    async function action(path, okMsg) {
        try {
            const res = await QF.api(path, { method: 'POST' });
            QF.toast(res.message || okMsg);
            refresh();
        } catch (e) { QF.toast(e.message, 'error'); }
    }

    // counter card action buttons (delegated)
    counterCards.addEventListener('click', (e) => {
        const act = e.target.closest('.act-btn');
        if (act) {
            action(`/api/staff/${act.dataset.act}/${act.dataset.id}`, 'Done');
            return;
        }
        const st = e.target.closest('.ctr-status-btn');
        if (st) {
            action(`/api/staff/counter/${st.dataset.id}/status?status=${st.dataset.status}`, 'Status updated');
        }
    });

    callNextBtn.addEventListener('click', async () => {
        const counterId = actingSelect.value;
        if (!counterId || !activeServiceId) { QF.toast('Select a counter and service', 'error'); return; }
        await action(`/api/staff/call-next?counterId=${counterId}&serviceId=${activeServiceId}`, 'Next token called');
    });

    async function callSpecific(tokenId) {
        const counterId = actingSelect.value;
        if (!counterId) { QF.toast('Select an acting counter first', 'error'); return; }
        await action(`/api/staff/call/${tokenId}?counterId=${counterId}`, 'Token called');
    }

    refresh();
    poller = QF.poll(refresh, 3000);
    poller.start();
    window.addEventListener('beforeunload', () => poller && poller.stop());
});
