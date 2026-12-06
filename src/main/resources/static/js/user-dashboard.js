/**
 * User dashboard polling — refreshes active tokens + history every 4s.
 */
document.addEventListener('DOMContentLoaded', () => {
    const container = document.getElementById('activeTokens');
    const historyBody = document.getElementById('historyBody');
    let poller = null;

    function esc(s) { return QF.escapeHtml(s); }

    function tokenCard(t) {
        const pos = t.status === 'WAITING' ? (t.queuePosition ?? '—') : '—';
        const ahead = t.status === 'WAITING' && t.queuePosition > 1 ? t.queuePosition - 1 : 0;
        const eta = t.status === 'WAITING'
            ? (t.etaMinutes == null ? 'No counters' : esc(t.etaMinutes) + ' min')
            : (t.status === 'SERVING' || t.status === 'CALLED' ? 'Now' : '—');
        const cancelBtn = t.status === 'WAITING'
            ? `<button class="btn btn-sm btn-outline-danger mt-1 cancel-token-btn" data-id="${t.id}">Cancel</button>` : '';

        return `
        <div class="card card-qf token-card mb-3" id="token-${t.id}">
            <div class="card-body">
                <div class="row align-items-center">
                    <div class="col-md-3 text-center text-md-start">
                        <div class="token-number">${esc(t.tokenNumber)}</div>
                        <div class="text-muted small">${esc(t.serviceName)}</div>
                    </div>
                    <div class="col-md-3 text-center">
                        ${QF.statusBadge(t.status)}
                        <div class="mt-1">${QF.priorityBadge(t.priority)}</div>
                        ${t.counterNumber ? `<div class="text-muted small mt-1">Counter ${esc(t.counterNumber)}</div>` : ''}
                    </div>
                    <div class="col-md-3 text-center">
                        <div class="text-muted small">Queue Position</div>
                        <div class="fs-4 fw-bold">${pos}</div>
                        <div class="text-muted small">People ahead: ${ahead}</div>
                    </div>
                    <div class="col-md-3 text-center">
                        <div class="text-muted small">Est. Wait</div>
                        <div class="fs-4 fw-bold text-primary">${eta}</div>
                        ${cancelBtn}
                    </div>
                </div>
            </div>
        </div>`;
    }

    function emptyState() {
        return `<div class="card-qf"><div class="empty-state">
            <i class="bi bi-ticket"></i><h5>No active tokens</h5>
            <p>You don't have any waiting tokens right now.</p>
            <a href="/user/take-token" class="btn btn-qf">Take a Token</a>
        </div></div>`;
    }

    function historyRow(t) {
        const d = t.createdAt ? new Date(t.createdAt).toLocaleString(undefined,
            { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '—';
        return `<tr><td class="fw-bold">${esc(t.tokenNumber)}</td><td>${esc(t.serviceName)}</td>
            <td>${QF.statusBadge(t.status)}</td><td>${esc(t.priority)}</td><td>${d}</td></tr>`;
    }

    async function refresh() {
        try {
            const res = await QF.api('/api/tokens/my/active');
            const tokens = res.data || [];
            container.innerHTML = tokens.length ? tokens.map(tokenCard).join('') : emptyState();
            bindCancelButtons();
        } catch (e) { console.warn(e); }

        try {
            const res = await QF.api('/api/tokens/my/history');
            const hist = (res.data || []).slice(0, 10);
            historyBody.innerHTML = hist.length
                ? hist.map(historyRow).join('')
                : '<tr><td colspan="5" class="text-center text-muted py-4">No history yet</td></tr>';
        } catch (e) { /* history non-critical */ }
    }

    function bindCancelButtons() {
        container.querySelectorAll('.cancel-token-btn').forEach(btn => {
            btn.onclick = async () => {
                if (!confirm('Cancel this token?')) return;
                try {
                    await QF.api(`/api/tokens/${btn.dataset.id}/cancel`, { method: 'POST' });
                    QF.toast('Token cancelled.');
                    refresh();
                } catch (e) { QF.toast(e.message, 'error'); }
            };
        });
    }

    refresh();
    poller = QF.poll(refresh, 4000);
    poller.start();
    window.addEventListener('beforeunload', () => poller && poller.stop());
});
