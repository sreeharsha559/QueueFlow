/**
 * Shared notification polling for all dashboards.
 * Polls unread count every 10s and refreshes the dropdown on open.
 */
document.addEventListener('DOMContentLoaded', () => {
    const badge = document.getElementById('notifBadge');
    const list = document.getElementById('notifList');
    if (!badge || !list) return;

    let lastIds = new Set();

    function renderNotifications(items) {
        if (!items || items.length === 0) {
            list.innerHTML = '<div class="notif-item text-muted small">No notifications</div>';
            return;
        }
        list.innerHTML = items.map(n => `
            <div class="notif-item ${n.read ? '' : 'unread'}" data-id="${n.id}">
                <div class="d-flex justify-content-between">
                    <span class="badge bg-light text-dark border small">${QF.escapeHtml(n.type.replace(/_/g, ' '))}</span>
                    <span class="notif-time">${QF.escapeHtml(formatTime(n.createdAt))}</span>
                </div>
                <div class="notif-msg mt-1">${QF.escapeHtml(n.message)}</div>
            </div>`).join('');

        list.querySelectorAll('.notif-item').forEach(el => {
            el.addEventListener('click', async () => {
                const id = el.dataset.id;
                try {
                    await QF.api(`/api/notifications/${id}/read`, { method: 'POST' });
                    el.classList.remove('unread');
                    refreshCount();
                } catch (e) { /* ignore */ }
            });
        });
    }

    function formatTime(iso) {
        try {
            const d = new Date(iso);
            return d.toLocaleString(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' });
        } catch { return ''; }
    }

    async function refreshCount() {
        try {
            const res = await QF.api('/api/notifications/unread-count');
            const count = res.count || 0;
            badge.textContent = count;
            badge.classList.toggle('d-none', count === 0);
        } catch (e) { /* silent */ }
    }

    async function refreshList() {
        try {
            const res = await QF.api('/api/notifications/recent');
            renderNotifications(res.data || []);
        } catch (e) { /* silent */ }
    }

    document.getElementById('markAllReadBtn')?.addEventListener('click', async (e) => {
        e.stopPropagation();
        try {
            await QF.api('/api/notifications/read-all', { method: 'POST' });
            list.querySelectorAll('.unread').forEach(el => el.classList.remove('unread'));
            refreshCount();
        } catch (err) { QF.toast(err.message, 'error'); }
    });

    document.getElementById('notifBellBtn')?.addEventListener('show.bs.dropdown', refreshList);

    refreshCount();
    QF.poll(refreshCount, 10000).start();
});
