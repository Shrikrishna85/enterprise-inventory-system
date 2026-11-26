(() => {
    "use strict";

    const API = "/api";
    const ORDER_STATUSES = ["PENDING", "CONFIRMED", "PROCESSING", "SHIPPED", "DELIVERED", "CANCELLED", "REFUNDED"];
    const state = { user: null, csrfToken: null, products: [], categories: [], orders: [], users: [], page: "dashboard" };
    const $ = (selector, root = document) => root.querySelector(selector);
    const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];

    function escapeHtml(value) {
        return String(value ?? "").replace(/[&<>"']/g, character => ({
            "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
        })[character]);
    }

    function availableOrderStatuses(order) {
        const transitions = {
            PENDING: ["CONFIRMED", "CANCELLED"],
            CONFIRMED: ["PROCESSING", "CANCELLED"],
            PROCESSING: ["SHIPPED", "CANCELLED"],
            SHIPPED: ["DELIVERED"],
            DELIVERED: state.user.role === "ADMIN"
                && ["PAID", "PARTIAL"].includes(order.paymentStatus) ? ["REFUNDED"] : [],
            CANCELLED: [],
            REFUNDED: []
        };
        return [order.status, ...(transitions[order.status] || [])];
    }

    function availablePaymentStatuses(order) {
        const statuses = ["PENDING", "PAID", "PARTIAL", "FAILED"];
        if (order.paymentStatus === "REFUNDED") return ["REFUNDED"];
        if (["DELIVERED", "CANCELLED"].includes(order.status)
                && ["PAID", "PARTIAL"].includes(order.paymentStatus)) {
            statuses.push("REFUNDED");
        }
        return [...new Set([order.paymentStatus, ...statuses])];
    }

    function money(value) {
        return new Intl.NumberFormat(undefined, { style: "currency", currency: "USD" }).format(Number(value || 0));
    }

    function date(value) {
        if (!value) return "—";
        const parsed = new Date(value);
        return Number.isNaN(parsed.getTime()) ? "—" : parsed.toLocaleDateString();
    }

    async function api(path, options = {}) {
        const method = (options.method || "GET").toUpperCase();
        const headers = new Headers(options.headers || {});
        if (options.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
        if (!["GET", "HEAD", "OPTIONS"].includes(method) && state.csrfToken) {
            headers.set("X-CSRF-TOKEN", state.csrfToken);
        }
        let response;
        try {
            response = await fetch(`${API}${path}`, {
                ...options, method, headers, credentials: "same-origin"
            });
        } catch {
            throw new Error("Unable to reach the inventory server. Check that the application is running.");
        }
        const text = await response.text();
        let payload = {};
        if (text) {
            try { payload = JSON.parse(text); }
            catch { payload = {}; }
        }
        if (!response.ok) {
            if (response.status === 401 && path !== "/auth/login" && path !== "/auth/me") {
                showLogin();
            }
            const fallback = response.status === 404
                ? "The inventory API is unavailable. Start the Java application and try again."
                : `The server could not complete the request (${response.status}).`;
            const error = new Error(payload.message || fallback);
            error.status = response.status;
            throw error;
        }
        return payload;
    }

    function toast(message, type = "success") {
        const container = $("#toastContainer");
        const item = document.createElement("div");
        item.className = `toast ${type}`;
        item.textContent = message;
        container.append(item);
        window.setTimeout(() => item.remove(), 3500);
    }

    function setBusy(form, busy) {
        const button = $('button[type="submit"]', form);
        if (!button) return;
        button.disabled = busy;
        $(".btn-text", button)?.classList.toggle("hidden", busy);
        $(".btn-loader", button)?.classList.toggle("hidden", !busy);
    }

    function showLogin() {
        state.user = null;
        state.csrfToken = null;
        $("#app").classList.add("hidden");
        $("#loginModal").classList.add("is-open");
    }

    function showApp(user, csrfToken) {
        state.user = user;
        state.csrfToken = csrfToken;
        $("#loginModal").classList.remove("is-open");
        $("#app").classList.remove("hidden");
        const isAdmin = user.role === "ADMIN";
        $$(".admin-only").forEach(element => element.classList.toggle("hidden", !isAdmin));
        $("#userName").textContent = user.fullName;
        $("#userRole").textContent = isAdmin ? "Administrator" : "Staff";
        $("#userAvatar").textContent = user.fullName.split(/\s+/).slice(0, 2).map(name => name[0]).join("").toUpperCase();
        const requestedPage = location.hash.slice(1);
        navigate(pages().includes(requestedPage) && (isAdmin || !["categories", "users", "reports"].includes(requestedPage))
            ? requestedPage : "dashboard");
    }

    function pages() {
        return $$(".page").map(page => page.id.replace(/Page$/, ""));
    }

    async function restoreSession() {
        try {
            const result = await api("/auth/me");
            showApp(result.user, result.csrfToken);
        } catch (error) {
            showLogin();
            if (error.status !== 401) {
                const message = $("#loginError");
                message.textContent = error.message;
                message.classList.remove("hidden");
            }
        }
    }

    async function navigate(page) {
        if (!pages().includes(page)) page = "dashboard";
        if (!state.user || (!state.user.role.includes("ADMIN") && ["categories", "users", "reports"].includes(page))) {
            page = "dashboard";
        }
        state.page = page;
        location.hash = page;
        $$(".nav-link").forEach(link => link.classList.toggle("active", link.dataset.page === page));
        $$(".page").forEach(section => section.classList.toggle("active", section.id === `${page}Page`));
        const titles = {
            dashboard: ["Dashboard", "Overview of your inventory system"],
            products: ["Products", "Manage your product inventory"],
            orders: ["Orders", "Track and manage customer orders"],
            categories: ["Categories", "Manage product categories"],
            users: ["Users", "Manage system users"],
            reports: ["Reports", "Business intelligence and insights"]
        };
        $("#currentPageTitle").textContent = titles[page][0];
        $("#currentPageSubtitle").textContent = titles[page][1];
        document.title = `${titles[page][0]} | InventoryPro`;
        $("#sidebar").classList.remove("open");
        try {
            if (page === "dashboard") await loadDashboard();
            if (page === "products") await loadProducts();
            if (page === "orders") await loadOrders();
            if (page === "categories") await loadCategories();
            if (page === "users") await loadUsers();
            if (page === "reports") await loadReports();
        } catch (error) {
            toast(error.message, "error");
        }
    }

    async function loadProducts() {
        const [result, categoryResult] = await Promise.all([
            api(state.user.role === "ADMIN" ? "/products/all" : "/products"),
            api(state.user.role === "ADMIN" ? "/categories/all" : "/categories")
        ]);
        state.products = result.data;
        state.categories = categoryResult.data;
        fillCategoryFilters();
        renderProducts();
        updateBadges();
    }

    async function loadCategories() {
        const [categoryResult, productResult] = await Promise.all([
            api("/categories/all"), api("/products/all")
        ]);
        state.categories = categoryResult.data;
        state.products = productResult.data;
        renderCategories();
    }

    async function loadOrders() {
        const [result, productResult, categoryResult] = await Promise.all([
            api("/orders"),
            api(state.user.role === "ADMIN" ? "/products/all" : "/products"),
            api(state.user.role === "ADMIN" ? "/categories/all" : "/categories")
        ]);
        state.orders = result.data;
        state.products = productResult.data;
        state.categories = categoryResult.data;
        fillCategoryFilters();
        renderOrders();
        updateBadges();
    }

    async function loadUsers() {
        const result = await api("/users");
        state.users = result.data;
        renderUsers();
    }

    async function loadDashboard() {
        const admin = state.user.role === "ADMIN";
        const calls = [
            api(admin ? "/products/all" : "/products"),
            api("/products/low-stock"),
            api(`/orders/recent?limit=8`),
            api("/orders")
        ];
        if (admin) calls.push(api("/orders/analytics/revenue"), api("/orders/analytics/by-status"), api("/orders/analytics/monthly-revenue"));
        const results = await Promise.all(calls);
        state.products = results[0].data;
        state.orders = results[3].data;
        const lowStock = results[1].data;
        const recent = results[2].data;
        $("#totalProducts").textContent = state.products.filter(product => product.active).length;
        $("#totalOrders").textContent = state.orders.length;
        $("#lowStockCount").textContent = lowStock.length;
        $("#lowStockBadge").textContent = lowStock.length;
        $("#notificationCount").textContent = lowStock.length;
        $("#totalRevenue").textContent = admin ? money(results[4].totalRevenue) : "—";
        renderLowStock(lowStock);
        renderRecentOrders(recent);
        if (admin) {
            const statuses = results[5].data;
            drawChart("statusChart", statuses.map(row => row.status), statuses.map(row => row.count), "bar", "#59458d");
            const revenue = results[6].data.slice().reverse();
            drawChart("revenueChart", revenue.map(row => row.month), revenue.map(row => row.revenue), "line", "#c8a75e");
        } else {
            drawChart("revenueChart", [], [], "line", "#c8a75e");
            drawChart("statusChart", [], [], "bar", "#59458d");
        }
        updateBadges();
    }

    async function loadReports() {
        const [monthly, top, category, staff] = await Promise.all([
            api("/orders/analytics/monthly-revenue"),
            api("/orders/analytics/top-products"),
            api("/orders/analytics/by-category"),
            api("/orders/analytics/staff-performance")
        ]);
        drawChart("monthlyRevenueChart", monthly.data.slice().reverse().map(row => row.month),
            monthly.data.slice().reverse().map(row => row.revenue), "bar", "#c8a75e");
        drawChart("categoryRevenueChart", category.data.map(row => row.category),
            category.data.map(row => row.revenue), "bar", "#16835d");
        renderSimpleRows("#topProductsTable tbody", top.data,
            row => `<td>${escapeHtml(row.rank)}</td><td>${escapeHtml(row.name)}</td><td>${escapeHtml(row.unitsSold)}</td><td>${money(row.revenue)}</td>`,
            4, "No sales recorded");
        renderSimpleRows("#staffPerformanceTable tbody", staff.data,
            row => `<td>${escapeHtml(row.name)}</td><td>${escapeHtml(row.ordersProcessed)}</td><td>${money(row.totalSales)}</td>`,
            3, "No staff activity");
    }

    function renderProducts() {
        const query = ($("#productSearch").value || "").trim().toLowerCase();
        const category = $("#categoryFilter").value;
        const stock = $("#stockFilter").value;
        const rows = state.products.filter(product => {
            const matchesQuery = !query || `${product.name} ${product.sku}`.toLowerCase().includes(query);
            const matchesCategory = !category || String(product.categoryId) === category;
            const isLow = product.stockQuantity <= product.reorderLevel;
            return matchesQuery && matchesCategory &&
                (!stock || (stock === "low" && isLow) || (stock === "out" && product.stockQuantity === 0)
                    || (stock === "ok" && !isLow));
        });
        const body = $("#productsTable tbody");
        body.innerHTML = rows.length ? rows.map(product => `<tr>
            <td>${escapeHtml(product.sku)}</td>
            <td><strong>${escapeHtml(product.name)}</strong></td>
            <td>${escapeHtml(product.categoryName || categoryName(product.categoryId))}</td>
            <td>${money(product.unitPrice)}</td>
            <td>${money(product.costPrice)}</td>
            <td>${escapeHtml(product.stockQuantity)}</td>
            <td>${escapeHtml(product.reorderLevel)}</td>
            <td><span class="status ${product.active ? "active" : "inactive"}">${product.active ? "Active" : "Inactive"}</span></td>
            <td><div class="row-actions">
                ${state.user.role === "ADMIN" ? `<button class="btn btn-outline btn-sm" data-action="edit-product" data-id="${product.id}">Edit</button>
                <button class="btn btn-danger btn-sm" data-action="delete-product" data-id="${product.id}">Deactivate</button>` : "—"}
            </div></td>
        </tr>`).join("") : `<tr><td class="empty-state" colspan="9">No matching products found</td></tr>`;
        $("#productsPaginationInfo").textContent = `Showing ${rows.length} of ${state.products.length} products`;
    }

    function renderCategories() {
        $("#categoriesTable tbody").innerHTML = state.categories.length ? state.categories.map(category => {
            const count = state.products.filter(product => product.categoryId === category.id).length;
            return `<tr>
                <td><strong>${escapeHtml(category.name)}</strong></td>
                <td>${escapeHtml(category.description || "—")}</td>
                <td>${count}</td>
                <td><span class="status ${category.active ? "active" : "inactive"}">${category.active ? "Active" : "Inactive"}</span></td>
                <td>${date(category.createdAt)}</td>
                <td><div class="row-actions">
                    <button class="btn btn-outline btn-sm" data-action="edit-category" data-id="${category.id}">Edit</button>
                    <button class="btn btn-danger btn-sm" data-action="delete-category" data-id="${category.id}">Deactivate</button>
                </div></td>
            </tr>`;
        }).join("") : `<tr><td class="empty-state" colspan="6">No categories found</td></tr>`;
        fillCategoryFilters();
    }

    function renderOrders() {
        const query = ($("#orderSearch").value || "").trim().toLowerCase();
        const status = $("#orderStatusFilter").value;
        const payment = $("#paymentStatusFilter").value;
        const rows = state.orders.filter(order => {
            const matchesQuery = !query || `${order.orderNumber} ${order.customerName} ${order.customerEmail || ""}`.toLowerCase().includes(query);
            return matchesQuery && (!status || order.status === status) && (!payment || order.paymentStatus === payment);
        });
        $("#ordersTable tbody").innerHTML = rows.length ? rows.map(order => `<tr>
            <td><strong>${escapeHtml(order.orderNumber)}</strong></td>
            <td>${escapeHtml(order.customerName)}</td>
            <td>${escapeHtml(order.customerEmail || "—")}</td>
            <td>${order.orderItems?.length ?? "—"}</td>
            <td><span class="status ${escapeHtml(order.status.toLowerCase())}">${escapeHtml(order.status)}</span></td>
            <td><span class="status ${escapeHtml(order.paymentStatus.toLowerCase())}">${escapeHtml(order.paymentStatus)}</span></td>
            <td>${money(order.totalAmount)}</td>
            <td>${date(order.orderedAt)}</td>
            <td><div class="row-actions">
                <button class="btn btn-outline btn-sm" data-action="view-order" data-id="${order.id}">View</button>
                <select aria-label="Change order status" data-action="order-status" data-id="${order.id}">
                    ${availableOrderStatuses(order).map(value => `<option value="${value}" ${order.status === value ? "selected" : ""}>${value}</option>`).join("")}
                </select>
                ${state.user.role === "ADMIN" ? `<select aria-label="Change payment status" data-action="payment-status" data-id="${order.id}">
                    ${availablePaymentStatuses(order).map(value => `<option value="${value}" ${order.paymentStatus === value ? "selected" : ""}>${value}</option>`).join("")}
                </select>` : ""}
            </div></td>
        </tr>`).join("") : `<tr><td class="empty-state" colspan="9">No matching orders found</td></tr>`;
        $("#ordersPaginationInfo").textContent = `Showing ${rows.length} of ${state.orders.length} orders`;
    }

    function renderUsers() {
        $("#usersTable tbody").innerHTML = state.users.length ? state.users.map(user => `<tr>
            <td><strong>${escapeHtml(user.username)}</strong></td>
            <td>${escapeHtml(user.email)}</td>
            <td>${escapeHtml(user.fullName)}</td>
            <td>${escapeHtml(user.role)}</td>
            <td><span class="status ${user.active ? "active" : "inactive"}">${user.active ? "Active" : "Inactive"}</span></td>
            <td>${date(user.lastLoginAt)}</td>
            <td>${user.id === state.user.id ? "Current user" : `<button class="btn ${user.active ? "btn-danger" : "btn-outline"} btn-sm" data-action="user-active" data-id="${user.id}" data-active="${!user.active}">${user.active ? "Deactivate" : "Activate"}</button>`}</td>
        </tr>`).join("") : `<tr><td class="empty-state" colspan="7">No users found</td></tr>`;
    }

    function renderLowStock(products) {
        $("#lowStockTable tbody").innerHTML = products.length ? products.slice(0, 8).map(product => `<tr>
            <td>${escapeHtml(product.sku)}</td><td>${escapeHtml(product.name)}</td>
            <td>${escapeHtml(product.categoryName)}</td><td>${escapeHtml(product.stockQuantity)}</td>
            <td>${escapeHtml(product.reorderLevel)}</td>
            <td><span class="status ${product.stockQuantity === 0 ? "inactive" : "low"}">${product.stockQuantity === 0 ? "Out of stock" : "Low"}</span></td>
        </tr>`).join("") : `<tr><td class="empty-state" colspan="6">All products are above reorder level</td></tr>`;
    }

    function renderRecentOrders(orders) {
        $("#recentOrdersTable tbody").innerHTML = orders.length ? orders.map(order => `<tr>
            <td>${escapeHtml(order.orderNumber)}</td><td>${escapeHtml(order.customerName)}</td>
            <td><span class="status ${escapeHtml(order.status.toLowerCase())}">${escapeHtml(order.status)}</span></td>
            <td>${escapeHtml(order.paymentStatus)}</td><td>${money(order.totalAmount)}</td><td>${date(order.orderedAt)}</td>
        </tr>`).join("") : `<tr><td class="empty-state" colspan="6">No orders yet</td></tr>`;
    }

    function renderSimpleRows(selector, rows, rowHtml, columns, emptyMessage) {
        $(selector).innerHTML = rows.length
            ? rows.map(row => `<tr>${rowHtml(row)}</tr>`).join("")
            : `<tr><td class="empty-state" colspan="${columns}">${emptyMessage}</td></tr>`;
    }

    function drawChart(id, labels, values, type, color) {
        const canvas = $(`#${id}`);
        if (!canvas) return;
        const context = canvas.getContext("2d");
        const width = canvas.clientWidth || 500;
        const height = 250;
        const ratio = window.devicePixelRatio || 1;
        canvas.width = width * ratio;
        canvas.height = height * ratio;
        canvas.style.height = `${height}px`;
        context.scale(ratio, ratio);
        context.clearRect(0, 0, width, height);
        const padding = { left: 38, right: 12, top: 16, bottom: 42 };
        const chartWidth = width - padding.left - padding.right;
        const chartHeight = height - padding.top - padding.bottom;
        context.font = "11px Segoe UI, sans-serif";
        context.fillStyle = "#778195";
        context.strokeStyle = "#e9edf3";
        context.lineWidth = 1;
        for (let tick = 0; tick <= 4; tick++) {
            const y = padding.top + chartHeight * tick / 4;
            context.beginPath();
            context.moveTo(padding.left, y);
            context.lineTo(width - padding.right, y);
            context.stroke();
        }
        if (!labels.length || !values.length) {
            context.fillText("No data available", padding.left + 10, padding.top + chartHeight / 2);
            return;
        }
        const max = Math.max(1, ...values.map(Number));
        const step = chartWidth / values.length;
        const points = values.map((value, index) => ({
            x: padding.left + step * (index + 0.5),
            y: padding.top + chartHeight * (1 - Number(value) / max)
        }));
        context.strokeStyle = color;
        context.fillStyle = color;
        if (type === "line") {
            context.lineWidth = 2;
            context.beginPath();
            points.forEach((point, index) => index ? context.lineTo(point.x, point.y) : context.moveTo(point.x, point.y));
            context.stroke();
            points.forEach(point => {
                context.beginPath();
                context.arc(point.x, point.y, 3, 0, Math.PI * 2);
                context.fill();
            });
        } else {
            const barWidth = Math.max(5, step * 0.52);
            points.forEach((point, index) => {
                context.fillRect(point.x - barWidth / 2, point.y, barWidth, padding.top + chartHeight - point.y);
                context.save();
                context.translate(point.x, height - 11);
                context.rotate(-Math.PI / 5);
                context.textAlign = "right";
                context.fillStyle = "#778195";
                context.fillText(String(labels[index]), 0, 0);
                context.restore();
            });
            return;
        }
        points.forEach((point, index) => {
            context.fillStyle = "#778195";
            context.textAlign = "center";
            context.fillText(String(labels[index]), point.x, height - 14);
        });
    }

    function fillCategoryFilters() {
        const selects = [$("#categoryFilter"), $("#productCategory")].filter(Boolean);
        selects.forEach(select => {
            const current = select.value;
            const includeAll = select.id === "categoryFilter";
            select.innerHTML = `${includeAll ? '<option value="">All Categories</option>' : '<option value="">Select category</option>'}` +
                state.categories.filter(category => category.active).map(category =>
                    `<option value="${category.id}">${escapeHtml(category.name)}</option>`).join("");
            if (state.categories.some(category => String(category.id) === current)) select.value = current;
        });
        $$(".order-item-product").forEach(fillProductOptions);
    }

    function fillProductOptions(select) {
        const current = select.value;
        select.innerHTML = '<option value="">Select Product</option>' + state.products
            .filter(product => product.active && product.stockQuantity > 0)
            .map(product => `<option value="${product.id}">${escapeHtml(product.name)} (${escapeHtml(product.stockQuantity)} available)</option>`)
            .join("");
        select.value = current;
    }

    function categoryName(id) {
        return state.categories.find(category => category.id === id)?.name || "—";
    }

    function updateBadges() {
        $("#pendingOrdersBadge").textContent = state.orders.filter(order => order.status === "PENDING").length;
    }

    function openModal(id) {
        const modal = $(`#${id}`);
        modal?.classList.add("is-open");
        if (id === "orderModal") resetOrderForm();
    }

    function closeModal(modal) {
        modal.classList.remove("is-open");
    }

    function resetProductForm(product = null) {
        const form = $("#productForm");
        form.reset();
        $("#productId").value = product?.id || "";
        $("#productModalTitle").textContent = product ? "Edit Product" : "Add Product";
        $("#productSku").value = product?.sku || "";
        $("#productBarcode").value = product?.barcode || "";
        $("#productName").value = product?.name || "";
        $("#productDescription").value = product?.description || "";
        $("#productCategory").value = product?.categoryId || "";
        $("#productUnitPrice").value = product?.unitPrice ?? "";
        $("#productCostPrice").value = product?.costPrice ?? "";
        $("#productStock").value = product?.stockQuantity ?? 0;
        $("#productReorderLevel").value = product?.reorderLevel ?? 10;
        $("#productMaxStock").value = product?.maxStockLevel ?? 1000;
        $("#productWeight").value = product?.weightKg ?? "";
        $("#productDimensions").value = product?.dimensions || "";
        $("#productActive").checked = product?.active ?? true;
    }

    function resetOrderForm() {
        $("#orderForm").reset();
        $("#orderItemsContainer").innerHTML = "";
        addOrderItem();
        updateOrderTotals();
    }

    function addOrderItem() {
        const container = $("#orderItemsContainer");
        let row = $(".order-item-row", container);
        if (row) row = row.cloneNode(true);
        else {
            row = document.createElement("div");
            row.className = "order-item-row";
            row.innerHTML = `<select class="order-item-product" required><option value="">Select Product</option></select>
                <input type="number" class="order-item-qty" min="1" value="1" required>
                <input type="number" class="order-item-price" step="0.01" min="0" readonly>
                <input type="number" class="order-item-discount" step="0.01" min="0" value="0">
                <span class="order-item-total">${money(0)}</span>
                <button type="button" class="btn btn-icon btn-danger remove-item-btn" aria-label="Remove item">×</button>`;
        }
        $(".order-item-product", row).value = "";
        $(".order-item-qty", row).value = 1;
        $(".order-item-price", row).value = "";
        $(".order-item-discount", row).value = 0;
        $(".order-item-total", row).textContent = money(0);
        fillProductOptions($(".order-item-product", row));
        container.append(row);
    }

    function updateOrderTotals() {
        let subtotal = 0;
        let discount = 0;
        $$(".order-item-row").forEach(row => {
            const price = Number($(".order-item-price", row).value || 0);
            const quantity = Number($(".order-item-qty", row).value || 0);
            const itemDiscount = Number($(".order-item-discount", row).value || 0);
            subtotal += price * quantity;
            discount += itemDiscount;
            $(".order-item-total", row).textContent = money(Math.max(0, price * quantity - itemDiscount));
        });
        const taxable = Math.max(0, subtotal - discount);
        const tax = Math.round(taxable * 10) / 100;
        const shipping = taxable >= 100 ? 0 : 10;
        $("#orderSubtotal").textContent = money(subtotal);
        $("#orderTax").textContent = money(tax);
        $("#orderShipping").textContent = money(shipping);
        $("#orderDiscount").textContent = money(discount);
        $("#orderTotal").textContent = money(taxable + tax + shipping);
    }

    async function showOrder(orderId) {
        const result = await api(`/orders/${orderId}`);
        const order = result.data;
        $("#orderDetailTitle").textContent = `Order ${order.orderNumber}`;
        $("#orderDetailContent").innerHTML = `<div class="order-details">
            <div class="detail-grid">
                <div><span>Customer</span><strong>${escapeHtml(order.customerName)}</strong></div>
                <div><span>Email</span><strong>${escapeHtml(order.customerEmail || "—")}</strong></div>
                <div><span>Order status</span><strong>${escapeHtml(order.status)}</strong></div>
                <div><span>Payment status</span><strong>${escapeHtml(order.paymentStatus)}</strong></div>
                <div><span>Order date</span><strong>${date(order.orderedAt)}</strong></div>
                <div><span>Shipping address</span><strong>${escapeHtml(order.shippingAddress || "—")}</strong></div>
            </div>
            <h4>Items</h4>
            <div class="table-responsive"><table class="data-table"><thead><tr><th>Product</th><th>Quantity</th><th>Unit price</th><th>Total</th></tr></thead>
            <tbody>${(order.orderItems || []).map(item => `<tr><td>${escapeHtml(item.productName)}</td><td>${item.quantity}</td>
                <td>${money(item.unitPrice)}</td><td>${money(item.lineTotal)}</td></tr>`).join("")}</tbody></table></div>
            <div class="order-summary"><div class="summary-row"><span>Subtotal</span><span>${money(order.subtotal)}</span></div>
            <div class="summary-row"><span>Discount</span><span>${money(order.discountAmount)}</span></div>
            <div class="summary-row"><span>Tax</span><span>${money(order.taxAmount)}</span></div>
            <div class="summary-row"><span>Shipping</span><span>${money(order.shippingCost)}</span></div>
            <div class="summary-row total"><span>Total</span><span>${money(order.totalAmount)}</span></div></div>
        </div>`;
        openModal("orderDetailModal");
    }

    function csvExport() {
        const columns = ["sku", "name", "categoryName", "unitPrice", "costPrice", "stockQuantity", "reorderLevel"];
        const lines = [columns.join(","), ...state.products.map(product => columns.map(key =>
            `"${String(product[key] ?? "").replace(/"/g, '""')}"`).join(","))];
        const link = document.createElement("a");
        link.href = URL.createObjectURL(new Blob([lines.join("\r\n")], { type: "text/csv" }));
        link.download = "inventory-products.csv";
        link.click();
        URL.revokeObjectURL(link.href);
    }

    function bindEvents() {
        $("#loginForm").addEventListener("submit", async event => {
            event.preventDefault();
            const form = event.currentTarget;
            const error = $("#loginError");
            error.classList.add("hidden");
            error.textContent = "";
            setBusy(form, true);
            try {
                const result = await api("/auth/login", {
                    method: "POST",
                    body: JSON.stringify({
                        identifier: $("#loginIdentifier").value.trim(),
                        password: $("#loginPassword").value
                    })
                });
                showApp(result.user, result.csrfToken);
                form.reset();
            } catch (exception) {
                error.textContent = exception.message;
                error.classList.remove("hidden");
            } finally {
                setBusy(form, false);
            }
        });

        $("#logoutBtn").addEventListener("click", async () => {
            try { await api("/auth/logout", { method: "POST" }); }
            catch (error) { toast(error.message, "error"); }
            showLogin();
        });

        $$(".nav-link").forEach(link => link.addEventListener("click", event => {
            event.preventDefault();
            navigate(link.dataset.page);
        }));
        window.addEventListener("hashchange", () => {
            const page = location.hash.slice(1);
            if (pages().includes(page) && page !== state.page) navigate(page);
        });
        $("#mobileMenuBtn").addEventListener("click", () => $("#sidebar").classList.toggle("open"));
        $("#sidebarToggle").addEventListener("click", () => {
            if (window.matchMedia("(max-width: 760px)").matches) {
                $("#sidebar").classList.toggle("open");
            } else {
                document.body.classList.toggle("sidebar-collapsed");
            }
        });
        $("#notificationBtn").addEventListener("click", () => navigate("products"));
        $("#globalSearch").addEventListener("input", event => {
            if (state.page === "orders") {
                $("#orderSearch").value = event.target.value;
                renderOrders();
                return;
            }
            $("#productSearch").value = event.target.value;
            if (state.page !== "products") navigate("products");
            else renderProducts();
        });

        document.addEventListener("click", async event => {
            const openButton = event.target.closest("[data-modal]");
            if (openButton) {
                const formByModal = { productModal: "productForm", categoryModal: "categoryForm", userModal: "userForm" };
                const form = formByModal[openButton.dataset.modal];
                if (form) $(`#${form}`).reset();
                if (openButton.dataset.modal === "productModal") resetProductForm();
                if (openButton.dataset.modal === "categoryModal") {
                    $("#categoryId").value = "";
                    $("#categoryModalTitle").textContent = "Add Category";
                }
                if (openButton.dataset.modal === "userModal") $("#userId").value = "";
                openModal(openButton.dataset.modal);
            }
            if (event.target.closest(".modal-close")) closeModal(event.target.closest(".modal"));
            if (event.target.classList.contains("modal")) closeModal(event.target);

            const button = event.target.closest("[data-action]");
            if (!button) return;
            const id = Number(button.dataset.id);
            try {
                if (button.dataset.action === "edit-product") {
                    const product = state.products.find(item => item.id === id);
                    resetProductForm(product);
                    openModal("productModal");
                } else if (button.dataset.action === "delete-product") {
                    if (confirm("Deactivate this product?")) {
                        await api(`/products/${id}`, { method: "DELETE" });
                        toast("Product deactivated");
                        await loadProducts();
                    }
                } else if (button.dataset.action === "edit-category") {
                    const category = state.categories.find(item => item.id === id);
                    $("#categoryId").value = category.id;
                    $("#categoryName").value = category.name;
                    $("#categoryDescription").value = category.description || "";
                    $("#categoryActive").checked = category.active;
                    $("#categoryModalTitle").textContent = "Edit Category";
                    openModal("categoryModal");
                } else if (button.dataset.action === "delete-category") {
                    if (confirm("Deactivate this category?")) {
                        await api(`/categories/${id}`, { method: "DELETE" });
                        toast("Category deactivated");
                        await loadCategories();
                    }
                } else if (button.dataset.action === "view-order") {
                    await showOrder(id);
                } else if (button.dataset.action === "user-active") {
                    await api(`/users/${id}/active`, {
                        method: "PATCH", body: JSON.stringify({ active: button.dataset.active === "true" })
                    });
                    toast("User status updated");
                    await loadUsers();
                }
            } catch (error) { toast(error.message, "error"); }
        });

        $("#productSearch").addEventListener("input", renderProducts);
        $("#categoryFilter").addEventListener("change", renderProducts);
        $("#stockFilter").addEventListener("change", renderProducts);
        $("#orderSearch").addEventListener("input", renderOrders);
        $("#orderStatusFilter").addEventListener("change", renderOrders);
        $("#paymentStatusFilter").addEventListener("change", renderOrders);
        $("#exportProductsBtn").addEventListener("click", csvExport);

        $("#productForm").addEventListener("submit", async event => {
            event.preventDefault();
            const form = event.currentTarget;
            setBusy(form, true);
            const id = $("#productId").value;
            const payload = {
                sku: $("#productSku").value.trim(), barcode: $("#productBarcode").value.trim() || null,
                name: $("#productName").value.trim(), description: $("#productDescription").value.trim() || null,
                categoryId: Number($("#productCategory").value), unitPrice: Number($("#productUnitPrice").value),
                costPrice: Number($("#productCostPrice").value || 0), stockQuantity: Number($("#productStock").value || 0),
                reorderLevel: Number($("#productReorderLevel").value || 0), maxStockLevel: Number($("#productMaxStock").value || 0),
                weightKg: $("#productWeight").value ? Number($("#productWeight").value) : null,
                dimensions: $("#productDimensions").value.trim() || null, active: $("#productActive").checked
            };
            try {
                await api(id ? `/products/${id}` : "/products", {
                    method: id ? "PUT" : "POST", body: JSON.stringify(payload)
                });
                closeModal($("#productModal"));
                toast(id ? "Product updated" : "Product created");
                await loadProducts();
            } catch (error) { toast(error.message, "error"); }
            finally { setBusy(form, false); }
        });

        $("#categoryForm").addEventListener("submit", async event => {
            event.preventDefault();
            const form = event.currentTarget;
            setBusy(form, true);
            const id = $("#categoryId").value;
            const payload = { name: $("#categoryName").value.trim(), description: $("#categoryDescription").value.trim(), active: $("#categoryActive").checked };
            try {
                await api(id ? `/categories/${id}` : "/categories", {
                    method: id ? "PUT" : "POST", body: JSON.stringify(payload)
                });
                closeModal($("#categoryModal"));
                toast(id ? "Category updated" : "Category created");
                await loadCategories();
            } catch (error) { toast(error.message, "error"); }
            finally { setBusy(form, false); }
        });

        $("#userForm").addEventListener("submit", async event => {
            event.preventDefault();
            const form = event.currentTarget;
            setBusy(form, true);
            const password = $("#userPassword").value;
            if (password !== $("#userConfirmPassword").value) {
                toast("Passwords do not match", "error");
                setBusy(form, false);
                return;
            }
            try {
                await api("/users", {
                    method: "POST",
                    body: JSON.stringify({
                        username: $("#userUsername").value.trim(), email: $("#userEmail").value.trim(),
                        fullName: $("#userFullName").value.trim(), password, role: $("#userRole").value
                    })
                });
                closeModal($("#userModal"));
                toast("User created");
                await loadUsers();
            } catch (error) { toast(error.message, "error"); }
            finally { setBusy(form, false); }
        });

        $("#orderForm").addEventListener("submit", async event => {
            event.preventDefault();
            const form = event.currentTarget;
            setBusy(form, true);
            const items = $$(".order-item-row").map(row => ({
                productId: Number($(".order-item-product", row).value),
                quantity: Number($(".order-item-qty", row).value),
                unitPrice: Number($(".order-item-price", row).value || 0),
                discount: Number($(".order-item-discount", row).value || 0)
            }));
            const payload = {
                customerName: $("#orderCustomerName").value.trim(),
                customerEmail: $("#orderCustomerEmail").value.trim() || null,
                customerPhone: $("#orderCustomerPhone").value.trim() || null,
                shippingAddress: $("#orderShippingAddress").value.trim() || null,
                billingAddress: $("#orderBillingAddress").value.trim() || null,
                orderItems: items
            };
            try {
                await api("/orders", { method: "POST", body: JSON.stringify(payload) });
                closeModal($("#orderModal"));
                toast("Order created and inventory updated");
                await loadOrders();
            } catch (error) { toast(error.message, "error"); }
            finally { setBusy(form, false); }
        });

        $("#addOrderItemBtn").addEventListener("click", addOrderItem);
        $("#orderItemsContainer").addEventListener("click", event => {
            const remove = event.target.closest(".remove-item-btn");
            if (!remove) return;
            if ($$(".order-item-row").length === 1) {
                toast("An order must contain at least one item", "error");
                return;
            }
            remove.closest(".order-item-row").remove();
            updateOrderTotals();
        });
        $("#orderItemsContainer").addEventListener("input", updateOrderTotals);
        $("#orderItemsContainer").addEventListener("change", event => {
            if (event.target.matches(".order-item-product")) {
                const product = state.products.find(item => String(item.id) === event.target.value);
                const row = event.target.closest(".order-item-row");
                $(".order-item-price", row).value = product?.unitPrice ?? "";
                $(".order-item-qty", row).max = product?.stockQuantity ?? "";
            }
            updateOrderTotals();
        });
        $("#ordersTable").addEventListener("change", async event => {
            const select = event.target.closest("select[data-action]");
            if (!select) return;
            const id = select.dataset.id;
            try {
                if (select.dataset.action === "order-status") {
                    await api(`/orders/${id}/status`, { method: "PATCH", body: JSON.stringify({ status: select.value }) });
                } else if (select.dataset.action === "payment-status") {
                    await api(`/orders/${id}/payment-status`, { method: "PATCH", body: JSON.stringify({ paymentStatus: select.value }) });
                }
                toast("Order updated");
                await loadOrders();
            } catch (error) {
                toast(error.message, "error");
                await loadOrders();
            }
        });

        $(".toggle-password").addEventListener("click", () => {
            const input = $("#loginPassword");
            input.type = input.type === "password" ? "text" : "password";
        });
    }

    bindEvents();
    restoreSession();
})();
