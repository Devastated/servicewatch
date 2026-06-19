(() => {
    "use strict";

    const state = {
        token: localStorage.getItem("sw_token"),
        user: null,
        services: [],
        summary: null,
        periodHours: 24,
        detailId: null
    };

    const $ = (selector) => document.querySelector(selector);

    const failureLabels = {
        NONE: "—",
        STATUS_DOWN: "Статус DOWN",
        STATUS_OUT_OF_SERVICE: "OUT_OF_SERVICE",
        STATUS_UNKNOWN: "Статус UNKNOWN",
        INVALID_STATUS: "Неизвестный статус",
        INVALID_RESPONSE: "Некорректный ответ",
        HTTP_ERROR: "HTTP-ошибка",
        TIMEOUT: "Таймаут",
        CONNECTION_REFUSED: "Соединение отклонено",
        CONNECTION_ERROR: "Ошибка соединения",
        DNS_ERROR: "DNS-ошибка",
        NETWORK_ERROR: "Сетевая ошибка",
        INVALID_URL: "Некорректный URL",
        INTERRUPTED: "Проверка прервана",
        INTERNAL_ERROR: "Внутренняя ошибка"
    };

    function escapeHtml(value) {
        return String(value ?? "")
            .replaceAll("&", "&amp;")
            .replaceAll("<", "&lt;")
            .replaceAll(">", "&gt;")
            .replaceAll('"', "&quot;")
            .replaceAll("'", "&#039;");
    }

    function formatDate(value) {
        if (!value) {
            return "—";
        }
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) {
            return "—";
        }
        return date.toLocaleString("ru-RU", {
            day: "2-digit",
            month: "2-digit",
            year: "numeric",
            hour: "2-digit",
            minute: "2-digit",
            second: "2-digit"
        });
    }

    function formatDuration(seconds) {
        const total = Math.max(0, Number(seconds) || 0);
        if (total < 60) {
            return `${total} сек`;
        }
        const days = Math.floor(total / 86400);
        const hours = Math.floor((total % 86400) / 3600);
        const minutes = Math.floor((total % 3600) / 60);
        const parts = [];
        if (days) parts.push(`${days} дн`);
        if (hours) parts.push(`${hours} ч`);
        if (minutes || parts.length === 0) parts.push(`${minutes} мин`);
        return parts.join(" ");
    }

    function statusBadge(status) {
        if (status === "UP") {
            return '<span class="badge badge-up">UP</span>';
        }
        if (status === "DOWN") {
            return '<span class="badge badge-down">DOWN</span>';
        }
        return '<span class="badge badge-unknown">НЕТ ДАННЫХ</span>';
    }

    function availabilityClass(percent) {
        if (percent === null || percent === undefined) return "";
        if (percent >= 99.5) return "good";
        if (percent >= 95) return "warn";
        return "bad";
    }

    function showToast(message, isError = false) {
        const toast = $("#toast");
        toast.textContent = message;
        toast.classList.toggle("error", isError);
        toast.hidden = false;
        window.clearTimeout(showToast.timer);
        showToast.timer = window.setTimeout(() => {
            toast.hidden = true;
        }, 4500);
    }

    async function api(path, options = {}) {
        const headers = {"Accept": "application/json", ...(options.headers || {})};
        if (options.body && !headers["Content-Type"]) {
            headers["Content-Type"] = "application/json";
        }
        if (state.token) {
            headers["Authorization"] = `Bearer ${state.token}`;
        }
        const response = await fetch(path, {...options, headers});
        if (response.status === 401 && !path.endsWith("/auth/login")) {
            logout(true);
            throw new Error("Сессия истекла. Войдите снова.");
        }
        if (!response.ok) {
            let message = `Ошибка ${response.status}`;
            try {
                const body = await response.json();
                if (body && body.message) {
                    message = body.message;
                }
                if (body && body.fieldErrors) {
                    message += ": " + Object.entries(body.fieldErrors)
                        .map(([field, text]) => `${field} — ${text}`)
                        .join("; ");
                }
            } catch (ignored) {
                // response is not JSON
            }
            throw new Error(message);
        }
        if (response.status === 204) {
            return null;
        }
        return response.json();
    }

    function getRange() {
        const to = new Date();
        const from = new Date(to.getTime() - state.periodHours * 3600 * 1000);
        return {from: from.toISOString(), to: to.toISOString()};
    }

    function periodCaption() {
        const labels = {1: "последний час", 24: "последние 24 часа", 168: "последние 7 дней", 720: "последние 30 дней"};
        $("#period-caption").textContent = `Период: ${labels[state.periodHours] || state.periodHours + " ч"}`;
    }

    function isAdmin() {
        return state.user && state.user.role === "ADMIN";
    }

    async function login(event) {
        event.preventDefault();
        const error = $("#login-error");
        const button = $("#login-button");
        error.hidden = true;
        button.disabled = true;
        try {
            const response = await api("/api/v1/auth/login", {
                method: "POST",
                body: JSON.stringify({
                    username: $("#login-username").value.trim(),
                    password: $("#login-password").value
                })
            });
            state.token = response.accessToken;
            state.user = {username: response.username, role: response.role};
            localStorage.setItem("sw_token", state.token);
            showApp();
            await loadDashboard();
        } catch (ex) {
            error.textContent = ex.message;
            error.hidden = false;
        } finally {
            button.disabled = false;
        }
    }

    function showApp() {
        $("#login-view").hidden = true;
        $("#app-view").hidden = false;
        $("#user-chip").textContent = state.user ? `${state.user.username} · ${state.user.role}` : "";
        $("#add-service-button").hidden = !isAdmin();
    }

    function showLogin() {
        $("#app-view").hidden = true;
        $("#login-view").hidden = false;
    }

    function logout(expired = false) {
        state.token = null;
        state.user = null;
        state.services = [];
        state.summary = null;
        state.detailId = null;
        localStorage.removeItem("sw_token");
        $("#login-password").value = "";
        showLogin();
        if (expired) {
            showToast("Сессия истекла. Войдите снова.", true);
        }
    }

    async function restoreSession() {
        if (!state.token) {
            showLogin();
            return;
        }
        try {
            state.user = await api("/api/v1/auth/me");
            showApp();
            await loadDashboard();
        } catch (ex) {
            logout();
        }
    }

    async function loadDashboard() {
        periodCaption();
        const {from, to} = getRange();
        const query = `?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`;
        try {
            const [services, summary] = await Promise.all([
                api("/api/v1/services"),
                api(`/api/v1/availability${query}`)
            ]);
            state.services = services;
            state.summary = summary;
            renderSummary();
            renderServices();
            renderDetailSelect();
            if (state.detailId && services.some(service => service.id === state.detailId)) {
                await loadDetail(state.detailId, false);
            } else {
                state.detailId = null;
                renderDetailPlaceholder();
            }
        } catch (ex) {
            showToast(ex.message, true);
        }
    }

    function renderSummary() {
        const services = state.services;
        const up = services.filter(service => service.currentStatus === "UP").length;
        const down = services.filter(service => service.currentStatus === "DOWN").length;
        const availability = state.summary ? state.summary.averageAvailabilityPercent : null;
        const html = `
            <article class="summary-card accent-blue">
                <div class="label">Всего сервисов</div>
                <div class="value">${services.length}</div>
                <div class="hint">${services.filter(service => !service.active).length} отключено</div>
            </article>
            <article class="summary-card accent-green">
                <div class="label">Доступны</div>
                <div class="value">${up}</div>
                <div class="hint">текущий статус UP</div>
            </article>
            <article class="summary-card accent-red">
                <div class="label">Недоступны</div>
                <div class="value">${down}</div>
                <div class="hint">текущий статус DOWN</div>
            </article>
            <article class="summary-card">
                <div class="label">Средняя доступность</div>
                <div class="value">${availability === null || availability === undefined ? "—" : availability + "%"}</div>
                <div class="hint">за выбранный период</div>
            </article>`;
        $("#summary-cards").innerHTML = html;
    }

    function availabilityFor(serviceId) {
        if (!state.summary) return null;
        return state.summary.services.find(item => item.serviceId === serviceId) || null;
    }

    function renderServices() {
        const body = $("#services-body");
        const empty = $("#services-empty");
        if (!state.services.length) {
            body.innerHTML = "";
            empty.hidden = false;
            return;
        }
        empty.hidden = true;
        body.innerHTML = state.services.map(service => {
            const availability = availabilityFor(service.id);
            const percent = availability ? availability.availabilityPercent : null;
            const downtime = availability ? availability.downtimeSeconds : 0;
            const activeHint = service.active ? "" : " · проверки приостановлены";
            const actions = [];
            actions.push(`<button class="btn btn-ghost btn-small" style="color:#146c94;border-color:#c7d5e8" data-action="detail" data-id="${service.id}">Периоды</button>`);
            if (isAdmin()) {
                actions.push(`<button class="btn btn-small" style="background:#e8f1f8;color:#146c94" data-action="check" data-id="${service.id}">Проверить</button>`);
                actions.push(`<button class="btn btn-small" style="background:#eef1f6;color:#33415a" data-action="edit" data-id="${service.id}">Изменить</button>`);
                actions.push(`<button class="btn btn-danger btn-small" data-action="delete" data-id="${service.id}">Удалить</button>`);
            }
            return `
                <tr>
                    <td>
                        <div class="service-name">${escapeHtml(service.name)}</div>
                        <div class="service-url">${escapeHtml(service.healthUrl)}${activeHint}</div>
                    </td>
                    <td>${statusBadge(service.currentStatus)}</td>
                    <td><span class="availability ${availabilityClass(percent)}">${percent === null || percent === undefined ? "—" : percent + "%"}</span>
                        <div class="service-url">${availability ? availability.downtimePeriodsCount + " период(ов)" : "нет данных"}</div>
                    </td>
                    <td>${downtime ? formatDuration(downtime) : "—"}</td>
                    <td>${formatDate(service.lastCheckedAt)}
                        <div class="service-url">${service.lastFailureType && service.lastFailureType !== "NONE" ? escapeHtml(failureLabels[service.lastFailureType] || service.lastFailureType) : ""}</div>
                    </td>
                    <td><div class="actions">${actions.join("")}</div></td>
                </tr>`;
        }).join("");
    }

    function renderDetailSelect() {
        const select = $("#detail-service");
        const current = state.detailId;
        if (!state.services.length) {
            select.innerHTML = '<option value="">Нет сервисов</option>';
            return;
        }
        select.innerHTML = state.services.map(service =>
            `<option value="${service.id}">${escapeHtml(service.name)}</option>`
        ).join("");
        if (current && state.services.some(service => service.id === current)) {
            select.value = String(current);
        } else {
            state.detailId = state.services[0].id;
            select.value = String(state.detailId);
        }
    }

    function renderDetailPlaceholder() {
        $("#detail-content").innerHTML =
            '<div class="empty-state">Выберите сервис, чтобы увидеть периоды недоступности и историю проверок.</div>';
    }

    async function loadDetail(serviceId, showErrors = true) {
        state.detailId = serviceId;
        $("#detail-service").value = String(serviceId);
        const {from, to} = getRange();
        const query = `?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`;
        const container = $("#detail-content");
        container.innerHTML = '<div class="empty-state">Загрузка…</div>';
        try {
            const [downtimes, checks] = await Promise.all([
                api(`/api/v1/services/${serviceId}/downtimes${query}`),
                api(`/api/v1/services/${serviceId}/checks${query}&limit=40`)
            ]);
            const downtimeItems = downtimes.length ? downtimes.map(item => `
                <div class="detail-item">
                    <div class="title">${statusBadge("DOWN")} ${formatDuration(item.durationSeconds)}</div>
                    <div class="line"><span>Начало</span><span>${formatDate(item.startedAt)}</span></div>
                    <div class="line"><span>Окончание</span><span>${item.ongoing ? "продолжается" : formatDate(item.endedAt)}</span></div>
                    <div class="line"><span>Причина</span><span>${escapeHtml(failureLabels[item.failureType] || item.failureType)}</span></div>
                    ${item.lastError ? `<div class="error">${escapeHtml(item.lastError)}</div>` : ""}
                </div>`).join("") : '<div class="empty-state">За выбранный период простоев нет.</div>';

            const checkItems = checks.length ? checks.map(item => `
                <div class="detail-item">
                    <div class="title">${statusBadge(item.status)} ${formatDate(item.checkedAt)}</div>
                    <div class="line"><span>Ответ</span><span>${item.httpStatus ?? "—"} · ${item.responseTimeMs} мс</span></div>
                    <div class="line"><span>Классификация</span><span>${escapeHtml(failureLabels[item.failureType] || item.failureType)}</span></div>
                    ${item.message ? `<div class="error" style="color:#68758d">${escapeHtml(item.message)}</div>` : ""}
                </div>`).join("") : '<div class="empty-state">Проверок за выбранный период нет.</div>';

            container.innerHTML = `
                <div class="detail-column">
                    <h3>Периоды недоступности</h3>
                    <div class="detail-list">${downtimeItems}</div>
                </div>
                <div class="detail-column">
                    <h3>Журнал проверок</h3>
                    <div class="detail-list">${checkItems}</div>
                </div>`;
        } catch (ex) {
            container.innerHTML = `<div class="empty-state">${escapeHtml(ex.message)}</div>`;
            if (showErrors) {
                showToast(ex.message, true);
            }
        }
    }

    function openModal(title, bodyHtml) {
        $("#modal-title").textContent = title;
        $("#modal-body").innerHTML = bodyHtml;
        $("#modal-backdrop").hidden = false;
    }

    function closeModal() {
        $("#modal-backdrop").hidden = true;
        $("#modal-body").innerHTML = "";
    }

    function openServiceModal(service) {
        const editing = Boolean(service);
        openModal(editing ? "Изменить сервис" : "Новый сервис", `
            <form id="service-form" class="stack">
                <label><span>Название</span>
                    <input name="name" maxlength="120" required value="${escapeHtml(service ? service.name : "")}">
                </label>
                <label><span>Описание</span>
                    <textarea name="description" maxlength="1000">${escapeHtml(service ? service.description || "" : "")}</textarea>
                </label>
                <label><span>URL health-эндпоинта</span>
                    <input name="healthUrl" maxlength="1000" required
                           placeholder="https://service.example.com/actuator/health"
                           value="${escapeHtml(service ? service.healthUrl : "")}">
                </label>
                <label><span>Таймаут проверки, мс</span>
                    <input name="timeoutMillis" type="number" min="100" max="60000"
                           value="${service ? service.timeoutMillis : 3000}">
                </label>
                <label class="check-row">
                    <input name="active" type="checkbox" ${!service || service.active ? "checked" : ""}>
                    <span>Проверять по расписанию</span>
                </label>
                <p id="service-form-error" class="form-error" hidden></p>
                <div class="modal-actions">
                    <button type="button" class="btn" style="background:#eef1f6;color:#33415a" id="service-cancel">Отмена</button>
                    <button type="submit" class="btn btn-primary">${editing ? "Сохранить" : "Добавить"}</button>
                </div>
            </form>`);

        $("#service-cancel").addEventListener("click", closeModal);
        $("#service-form").addEventListener("submit", async (event) => {
            event.preventDefault();
            const form = event.currentTarget;
            const error = $("#service-form-error");
            error.hidden = true;
            const payload = {
                name: form.name.value.trim(),
                description: form.description.value.trim(),
                healthUrl: form.healthUrl.value.trim(),
                timeoutMillis: Number(form.timeoutMillis.value),
                active: form.active.checked
            };
            try {
                if (editing) {
                    await api(`/api/v1/admin/services/${service.id}`, {
                        method: "PUT",
                        body: JSON.stringify(payload)
                    });
                } else {
                    await api("/api/v1/admin/services", {
                        method: "POST",
                        body: JSON.stringify(payload)
                    });
                }
                closeModal();
                showToast(editing ? "Сервис обновлён" : "Сервис добавлен");
                await loadDashboard();
            } catch (ex) {
                error.textContent = ex.message;
                error.hidden = false;
            }
        });
    }

    async function checkNow(serviceId, button) {
        button.disabled = true;
        button.textContent = "Проверка…";
        try {
            const result = await api(`/api/v1/admin/services/${serviceId}/check`, {method: "POST"});
            showToast(`Проверка завершена: ${result.status}`);
            await loadDashboard();
            if (state.detailId === serviceId) {
                await loadDetail(serviceId, false);
            }
        } catch (ex) {
            showToast(ex.message, true);
        } finally {
            button.disabled = false;
            button.textContent = "Проверить";
        }
    }

    async function deleteService(service) {
        if (!window.confirm(`Удалить сервис «${service.name}» вместе с историей проверок?`)) {
            return;
        }
        try {
            await api(`/api/v1/admin/services/${service.id}`, {method: "DELETE"});
            if (state.detailId === service.id) {
                state.detailId = null;
            }
            showToast("Сервис удалён");
            await loadDashboard();
        } catch (ex) {
            showToast(ex.message, true);
        }
    }

    function bindEvents() {
        $("#login-form").addEventListener("submit", login);
        $("#logout-button").addEventListener("click", () => logout());
        $("#refresh-button").addEventListener("click", () => loadDashboard());
        $("#add-service-button").addEventListener("click", () => openServiceModal(null));
        $("#modal-close").addEventListener("click", closeModal);
        $("#modal-backdrop").addEventListener("click", event => {
            if (event.target === $("#modal-backdrop")) {
                closeModal();
            }
        });
        $("#period-buttons").addEventListener("click", async (event) => {
            const button = event.target.closest("button[data-hours]");
            if (!button) return;
            state.periodHours = Number(button.dataset.hours);
            document.querySelectorAll("#period-buttons button").forEach(item =>
                item.classList.toggle("active", item === button));
            await loadDashboard();
        });
        $("#detail-service").addEventListener("change", async (event) => {
            if (event.target.value) {
                await loadDetail(Number(event.target.value));
            }
        });
        $("#services-body").addEventListener("click", async (event) => {
            const button = event.target.closest("button[data-action]");
            if (!button) return;
            const id = Number(button.dataset.id);
            const service = state.services.find(item => item.id === id);
            if (!service) return;
            switch (button.dataset.action) {
                case "detail":
                    await loadDetail(id);
                    document.querySelector("#detail-service").scrollIntoView({behavior: "smooth", block: "center"});
                    break;
                case "check":
                    await checkNow(id, button);
                    break;
                case "edit":
                    openServiceModal(service);
                    break;
                case "delete":
                    await deleteService(service);
                    break;
                default:
                    break;
            }
        });
        document.addEventListener("keydown", event => {
            if (event.key === "Escape" && !$("#modal-backdrop").hidden) {
                closeModal();
            }
        });
    }

    bindEvents();
    restoreSession();
})();
