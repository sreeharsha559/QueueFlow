/**
 * QueueFlow frontend helpers: CSRF-aware fetch + managed polling.
 * Polling provides near-real-time updates (every ~4s) — the database
 * remains the single source of truth. No WebSockets are used by design.
 */
window.QF = (() => {

    const csrfToken = () => document.querySelector('meta[name="_csrf"]')?.getAttribute('content') || '';
    const csrfHeader = () => document.querySelector('meta[name="_csrf_header"]')?.getAttribute('content') || 'X-CSRF-TOKEN';

    async function api(path, options = {}) {
        const opts = {
            headers: {
                'Content-Type': 'application/json',
                [csrfHeader()]: csrfToken(),
                ...(options.headers || {})
            },
            credentials: 'same-origin',
            ...options
        };
        if (opts.body && typeof opts.body !== 'string') {
            opts.body = JSON.stringify(opts.body);
        }
        const res = await fetch(path, opts);
        if (res.status === 401 || res.redirected) {
            window.location.href = '/login';
            return null;
        }
        const contentType = res.headers.get('content-type') || '';
        if (!contentType.includes('json')) {
            throw new Error('Unexpected response from server');
        }
        const data = await res.json();
        if (!res.ok) {
            const err = new Error(data.message || 'Request failed');
            err.data = data;
            throw err;
        }
        return data;
    }

    /**
     * Managed polling: runs `fn` every `intervalMs`, skips ticks while a
     * previous request is in-flight, pauses when the tab is hidden and
     * refreshes immediately when it becomes visible again.
     * Returns { start(), stop() }.
     */
    function poll(fn, intervalMs = 4000) {
        let timer = null;
        let inFlight = false;
        let stopped = false;

        async function tick() {
            if (stopped || inFlight) return;
            if (document.hidden) return;
            inFlight = true;
            try {
                await fn();
            } catch (e) {
                console.warn('Polling error:', e);
            } finally {
                inFlight = false;
            }
        }

        function schedule() {
            if (stopped) return;
            timer = setTimeout(async () => { await tick(); schedule(); }, intervalMs);
        }

        function onVisible() {
            if (!document.hidden && !stopped) tick();
        }
        document.addEventListener('visibilitychange', onVisible);

        return {
            start() { if (!stopped && timer === null) { tick(); schedule(); } },
            stop() {
                stopped = true;
                if (timer) clearTimeout(timer);
                timer = null;
                document.removeEventListener('visibilitychange', onVisible);
            }
        };
    }

    function toast(message, type = 'success') {
        // lightweight toast using Bootstrap
        const container = document.getElementById('toastContainer');
        if (!container) { alert(message); return; }
        const el = document.createElement('div');
        el.className = `toast align-items-center text-bg-${type === 'error' ? 'danger' : 'success'} border-0`;
        el.setAttribute('role', 'alert');
        el.innerHTML = `<div class="d-flex"><div class="toast-body">${escapeHtml(message)}</div>
            <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast"></button></div>`;
        container.appendChild(el);
        const t = new bootstrap.Toast(el, { delay: 3500 });
        t.show();
        el.addEventListener('hidden.bs.toast', () => el.remove());
    }

    function escapeHtml(s) {
        return String(s ?? '').replace(/[&<>"']/g, c =>
            ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    }

    function statusBadge(status) {
        return `<span class="badge status-badge badge-${escapeHtml(status)}">${escapeHtml(status)}</span>`;
    }

    function priorityBadge(p) {
        return `<span class="badge status-badge badge-${escapeHtml(p)}">${escapeHtml(p)}</span>`;
    }

    return { api, poll, toast, escapeHtml, statusBadge, priorityBadge };
})();
