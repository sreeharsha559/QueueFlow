/**
 * Take-a-token page: org → service cascade, priority select,
 * duplicate-submission protection, backend-confirmed result.
 */
document.addEventListener('DOMContentLoaded', () => {
    const orgSelect = document.getElementById('orgSelect');
    const serviceSelect = document.getElementById('serviceSelect');
    const serviceInfo = document.getElementById('serviceInfo');
    const generateBtn = document.getElementById('generateBtn');
    const genSpinner = document.getElementById('genSpinner');
    const genError = document.getElementById('genError');
    const result = document.getElementById('tokenResult');
    let submitting = false;

    orgSelect.addEventListener('change', async () => {
        serviceSelect.innerHTML = '<option value="">Loading…</option>';
        serviceSelect.disabled = true;
        generateBtn.disabled = true;
        serviceInfo.textContent = '';
        result.classList.add('d-none');
        const orgId = orgSelect.value;
        if (!orgId) {
            serviceSelect.innerHTML = '<option value="">Select a service…</option>';
            return;
        }
        try {
            const res = await QF.api(`/api/orgs/${orgId}/services`);
            const services = res.data || [];
            serviceSelect.innerHTML = services.length
                ? '<option value="">Select a service…</option>' +
                  services.map(s => `<option value="${s.id}" data-avg="${s.avgServiceTime}">${QF.escapeHtml(s.name)} (~${s.avgServiceTime} min)</option>`).join('')
                : '<option value="">No active services</option>';
            serviceSelect.disabled = services.length === 0;
        } catch (e) {
            serviceSelect.innerHTML = '<option value="">Failed to load services</option>';
        }
    });

    serviceSelect.addEventListener('change', () => {
        const opt = serviceSelect.selectedOptions[0];
        const avg = opt?.dataset.avg;
        serviceInfo.textContent = avg ? `Average service time: ~${avg} minutes` : '';
        generateBtn.disabled = !serviceSelect.value || submitting;
        result.classList.add('d-none');
    });

    generateBtn.addEventListener('click', async () => {
        if (submitting || !serviceSelect.value) return;
        submitting = true;
        genSpinner.classList.remove('d-none');
        generateBtn.disabled = true;
        genError.classList.add('d-none');
        result.classList.add('d-none');

        const priority = document.querySelector('input[name="priority"]:checked')?.value || 'NORMAL';
        try {
            const res = await QF.api('/api/tokens/generate', {
                method: 'POST',
                body: { serviceId: Number(serviceSelect.value), priorityType: priority }
            });
            const t = res.data;
            document.getElementById('resultTokenNumber').textContent = t.tokenNumber;
            document.getElementById('resultService').textContent =
                `${t.serviceName} — ${t.organizationName}`;
            result.classList.remove('d-none');
            QF.toast(res.message || 'Token generated!');
        } catch (e) {
            genError.textContent = e.message || 'Failed to generate token. Please try again.';
            genError.classList.remove('d-none');
        } finally {
            submitting = false;
            genSpinner.classList.add('d-none');
            generateBtn.disabled = !serviceSelect.value;
        }
    });
});
