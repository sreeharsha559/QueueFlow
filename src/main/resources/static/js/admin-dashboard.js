/**
 * Admin dashboard — renders Chart.js analytics from server-provided stats.
 * Stats refresh every 15s via /api/admin/analytics.
 */
document.addEventListener('DOMContentLoaded', () => {
    let chartPerDay, chartByService, chartByHour;
    const PALETTE = ['#4f46e5', '#7c3aed', '#06b6d4', '#f59e0b', '#10b981', '#ef4444', '#ec4899'];

    function initCharts(s) {
        const dayLabels = Object.keys(s.tokensPerDay || {});
        const dayData = Object.values(s.tokensPerDay || {});
        const svcLabels = Object.keys(s.tokensByService || {});
        const svcData = Object.values(s.tokensByService || {});
        const hourLabels = Object.keys(s.tokensByHour || {}).map(h => h + ':00');
        const hourData = Object.values(s.tokensByHour || {});

        chartPerDay = new Chart(document.getElementById('chartPerDay'), {
            type: 'bar',
            data: { labels: dayLabels, datasets: [{ label: 'Tokens', data: dayData,
                backgroundColor: '#4f46e5', borderRadius: 6 }] },
            options: { responsive: true, plugins: { legend: { display: false } },
                scales: { y: { beginAtZero: true, ticks: { precision: 0 } } } }
        });

        chartByService = new Chart(document.getElementById('chartByService'), {
            type: 'doughnut',
            data: { labels: svcLabels, datasets: [{ data: svcData,
                backgroundColor: PALETTE.slice(0, svcLabels.length || 1) }] },
            options: { responsive: true, plugins: { legend: { position: 'bottom' } } }
        });

        chartByHour = new Chart(document.getElementById('chartByHour'), {
            type: 'line',
            data: { labels: hourLabels, datasets: [{ label: 'Tokens', data: hourData,
                borderColor: '#4f46e5', backgroundColor: 'rgba(79,70,229,.12)', fill: true, tension: .35 }] },
            options: { responsive: true, plugins: { legend: { display: false } },
                scales: { y: { beginAtZero: true, ticks: { precision: 0 } } } }
        });
    }

    function updateCharts(s) {
        if (!chartPerDay) { initCharts(s); return; }
        chartPerDay.data.labels = Object.keys(s.tokensPerDay || {});
        chartPerDay.data.datasets[0].data = Object.values(s.tokensPerDay || {});
        chartPerDay.update();

        chartByService.data.labels = Object.keys(s.tokensByService || {});
        chartByService.data.datasets[0].data = Object.values(s.tokensByService || {});
        chartByService.data.datasets[0].backgroundColor = PALETTE.slice(0, chartByService.data.labels.length || 1);
        chartByService.update();

        chartByHour.data.labels = Object.keys(s.tokensByHour || {}).map(h => h + ':00');
        chartByHour.data.datasets[0].data = Object.values(s.tokensByHour || {});
        chartByHour.update();
    }

    // initial stats rendered server-side
    const initial = window.__stats || {};
    initCharts(initial);

    // refresh stats every 15s (non-operational page → slower polling)
    QF.poll(async () => {
        try {
            const res = await QF.api('/api/admin/analytics');
            updateCharts(res.data || {});
        } catch (e) { /* silent */ }
    }, 15000).start();
});
