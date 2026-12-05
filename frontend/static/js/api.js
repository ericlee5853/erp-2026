const USE_MOCK = false;
const API_BASE_URL = window.location.port === '8081' ? '' : 'http://localhost:8081';

function formatDt(val) {
    if (!val) return '-';
    return String(val).replace('T', ' ').slice(0, 19);
}

function paginateArray(arr, page = 0, size = 10) {
    const safeSize = Math.max(1, Number(size) || 10);
    const safePage = Math.max(0, Number(page) || 0);
    const totalElements = arr.length;
    const totalPages = Math.max(1, Math.ceil(totalElements / safeSize));
    const from = Math.min(safePage * safeSize, totalElements);
    const to = Math.min(from + safeSize, totalElements);
    return {
        content: arr.slice(from, to),
        totalElements,
        totalPages,
        page: safePage
    };
}

function normalizeEmployee(e) {
    if (!e) return {};
    let perms = [];
    if (Array.isArray(e.permissions)) {
        perms = [...e.permissions];
    } else if (e.permissions && typeof e.permissions === 'object') {
        perms = Object.keys(e.permissions);
    }

    if (perms.includes('EMPLOYEE_WRITE')) perms.push('EMPLOYEE_CREATE', 'EMPLOYEE_UPDATE');
    if (perms.includes('SALARY_WRITE')) perms.push('SALARY_UPDATE');
    if (perms.includes('PERMISSION_ADMIN')) perms.push('PERMISSION_MANAGE');
    if (perms.includes('PURCHASE_MANAGE')) perms.push('PURCHASE_CREATE', 'PURCHASE_READ', 'PURCHASE_COMPLETE');
    if (perms.includes('TAX_INVOICE_ISSUE')) perms.push('TAX_INVOICE_READ');

    return {
        ...e,
        id: e.employeeId ?? e.id,
        employeeId: e.employeeId ?? e.id,
        active: e.isActive ?? e.active ?? true,
        isActive: e.isActive ?? e.active ?? true,
        role: e.role || (e.isSystemAdmin || perms.includes('PERMISSION_ADMIN') ? 'ADMIN' : 'USER'),
        permissions: [...new Set(perms)]
    };
}

function normalizeNotice(n) {
    if (!n) return {};
    return {
        ...n,
        id: n.noticeId ?? n.id,
        noticeId: n.noticeId ?? n.id,
        pinned: n.isPinned ?? n.pinned ?? false,
        isPinned: n.isPinned ?? n.pinned ?? false,
        createdAt: formatDt(n.createdAt)
    };
}

function normalizeLeave(l) {
    if (!l) return {};
    return {
        ...l,
        id: l.leaveId ?? l.id,
        leaveId: l.leaveId ?? l.id,
        approverName: l.decidedByName ?? l.approverName ?? null,
        approvedAt: formatDt(l.decidedAt ?? l.approvedAt)
    };
}

function normalizeItem(i) {
    if (!i) return {};
    const id = i.itemId ?? i.id;
    return {
        ...i,
        id,
        itemId: id,
        code: i.code || `ITM-${String(id).padStart(3, '0')}`,
        name: i.itemName ?? i.name,
        itemName: i.itemName ?? i.name,
        isLowStock: Number(i.stockQty) <= Number(i.reorderLevel)
    };
}

function normalizeAsset(a) {
    if (!a) return {};
    return {
        ...a,
        id: a.assetRequestId ?? a.id,
        assetRequestId: a.assetRequestId ?? a.id,
        approverName: a.decidedByName ?? a.approverName ?? null,
        createdAt: formatDt(a.createdAt),
        approvedAt: formatDt(a.decidedAt ?? a.approvedAt)
    };
}

function normalizePurchase(p) {
    if (!p) return {};
    return {
        ...p,
        id: p.orderId ?? p.id,
        orderId: p.orderId ?? p.id,
        status: p.status === 'RECEIVED' ? 'COMPLETED' : p.status,
        createdAt: formatDt(p.orderedAt ?? p.createdAt),
        receivedAt: p.receivedAt ? formatDt(p.receivedAt) : null
    };
}

function normalizeTax(t) {
    if (!t) return {};
    const supply = Number(t.supplyAmount || 0);
    const tax = Number(t.taxAmount || 0);
    return {
        ...t,
        id: t.invoiceId ?? t.id,
        invoiceId: t.invoiceId ?? t.id,
        totalAmount: t.totalAmount ?? (supply + tax),
        itemName: t.itemName || '전자세금계산서 품목',
        ntsConfirmNum: t.externalRef ?? t.ntsConfirmNum ?? null,
        externalDocumentId: t.externalRef ?? t.externalDocumentId ?? null,
        requestedAt: formatDt(t.requestedAt),
        issuedAt: t.issuedAt ? formatDt(t.issuedAt) : null
    };
}

const api = {
    buildUrl(url, params = {}) {
        const entries = Object.entries(params || {}).filter(
            ([, v]) => v !== undefined && v !== null && v !== ''
        );
        if (entries.length === 0) return url;
        const qs = new URLSearchParams(entries).toString();
        return url.includes('?') ? `${url}&${qs}` : `${url}?${qs}`;
    },

    async rawFetch(method, url, body = null) {
        const targetUrl = url.startsWith('http') ? url : `${API_BASE_URL}${url}`;
        const csrfToken = document.querySelector('meta[name="_csrf"]')?.getAttribute('content');
        const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.getAttribute('content') || 'X-CSRF-TOKEN';

        const headers = {
            'Content-Type': 'application/json',
            'Accept': 'application/json'
        };
        if (csrfToken && method !== 'GET') {
            headers[csrfHeader] = csrfToken;
        }

        const config = {
            method,
            url: targetUrl,
            headers,
            withCredentials: true
        };
        if (body !== null && method !== 'GET') {
            config.data = body;
        }

        try {
            const response = await axios(config);
            if (response.status === 204) return null;
            return response.data;
        } catch (error) {
            const response = error.response;
            if (!response) {
                throw new Error('서버와 통신할 수 없습니다.');
            }

            if (response.status === 401) {
                if (!window.location.pathname.startsWith('/login')) {
                    alert('세션이 만료되었습니다. 다시 로그인해주세요.');
                    window.location.href = '/login';
                }
                throw new Error('Unauthorized');
            }
            if (response.status === 403) {
                alert('해당 작업에 대한 권한이 없습니다.');
                throw new Error('Forbidden');
            }

            const data = response.data;
            const msg = (data && data.message)
                ? data.message
                : (typeof data === 'string' && data ? data : `요청 처리 중 오류가 발생했습니다. (${response.status})`);
            throw new Error(msg);
        }
    },

    async request(method, url, body = null, params = {}) {
        const fullUrl = this.buildUrl(url, params);
        const [path, queryString] = fullUrl.split('?');
        const qs = new URLSearchParams(queryString || '');

        // 1. 인증 / 내 정보 / 대시보드
        if (method === 'GET' && (path === '/api/mypage' || path === '/api/me')) {
            const res = await this.rawFetch('GET', '/api/me');
            return normalizeEmployee(res);
        }
        if ((method === 'PUT' || method === 'POST') && path === '/api/mypage') {
            const res = await this.rawFetch('POST', '/api/mypage', body);
            return normalizeEmployee(res);
        }
        if (method === 'GET' && (path === '/api/dashboard' || path === '/api/dashboard/summary')) {
            const [leaveData, myAssets, noticesRes, emps, purchases, invoices] = await Promise.all([
                this.rawFetch('GET', '/api/leave/my').catch(() => ({})),
                this.rawFetch('GET', '/api/asset/my').catch(() => []),
                this.rawFetch('GET', '/api/board/list?page=0&size=5').catch(() => ({ content: [] })),
                this.rawFetch('GET', '/api/employee/list').catch(() => []),
                this.rawFetch('GET', '/api/purchase/orders').catch(() => []),
                this.rawFetch('GET', '/api/finance/tax-invoices').catch(() => [])
            ]);

            const myLeaves = leaveData.requests || [];
            const deptCounts = {};
            (emps || []).filter(e => e.isActive !== false).forEach(e => {
                const d = e.departmentName || '기타';
                deptCounts[d] = (deptCounts[d] || 0) + 1;
            });

            const recentNotices = (noticesRes.content || []).map(normalizeNotice);
            const myRecentRequests = [
                ...myLeaves.slice(0, 3).map(l => ({ title: `[휴가] ${l.leaveTypeName} (${l.startDate}~${l.endDate})`, status: l.status })),
                ...(myAssets || []).slice(0, 3).map(a => ({ title: `[비품] ${a.itemName} (${a.quantity}개)`, status: a.status }))
            ];

            const issuedInvoices = (invoices || []).filter(t => t.status === 'ISSUED');
            const totalInvoiceAmount = issuedInvoices.reduce((s, t) => s + Number(t.supplyAmount || 0) + Number(t.taxAmount || 0), 0);
            const monthlyPurchaseSpend = (purchases || [])
                .filter(p => p.status === 'RECEIVED' || p.status === 'COMPLETED')
                .reduce((s, p) => s + Number(p.receivedUnitPrice ?? p.orderedUnitPrice ?? 0) * Number(p.orderedQty || 0), 0);

            return {
                myLeave: {
                    pending: myLeaves.filter(l => l.status === 'PENDING').length,
                    approved: myLeaves.filter(l => l.status === 'APPROVED').length
                },
                myAsset: {
                    pending: (myAssets || []).filter(a => a.status === 'PENDING').length,
                    approved: (myAssets || []).filter(a => a.status === 'APPROVED').length
                },
                remainAnnual: leaveData.remainingDays ?? 0,
                totalAnnual: leaveData.totalGrantedDays ?? 0,
                totalNoticeCount: noticesRes.totalElements ?? recentNotices.length,
                recentNotices,
                myRecentRequests,
                deptCounts,
                activeUserCount: (emps || []).filter(e => e.isActive !== false).length,
                pendingPurchaseCount: (purchases || []).filter(p => p.status === 'PENDING').length,
                monthlyPurchaseSpend,
                totalInvoiceAmount,
                totalInvoiceCount: issuedInvoices.length
            };
        }

        // 2. 사원 / 인사
        if (method === 'GET' && path === '/api/employees/options') {
            const data = await this.rawFetch('GET', '/api/org/codes');
            return {
                departments: (data.departments || []).map(d => ({ id: d.departmentId, name: d.departmentName })),
                teams: (data.teams || []).map(t => ({ id: t.teamId, departmentId: t.departmentId, name: t.teamName })),
                grades: (data.grades || []).map(g => ({ id: g.gradeId, name: g.gradeName })),
                titles: (data.titles || []).map(t => ({ id: t.titleId, name: t.titleName }))
            };
        }
        if (method === 'GET' && (path === '/api/employees' || path === '/api/employees/list')) {
            const kw = (qs.get('keyword') || qs.get('q') || '').trim().toLowerCase();
            const type = qs.get('type') || 'all';
            const list = await this.rawFetch('GET', '/api/employee/list');
            let mapped = (list || []).map(normalizeEmployee);
            if (kw) {
                mapped = mapped.filter(e => {
                    if (type === 'name') return (e.employeeName || '').toLowerCase().includes(kw);
                    if (type === 'dept') return (e.departmentName || '').toLowerCase().includes(kw);
                    if (type === 'team') return (e.teamName || '').toLowerCase().includes(kw);
                    if (type === 'empNo') return (e.employeeNumber || '').includes(kw);
                    return (e.employeeName || '').toLowerCase().includes(kw) ||
                        (e.employeeNumber || '').includes(kw) ||
                        (e.departmentName || '').toLowerCase().includes(kw);
                });
            }
            return paginateArray(mapped, qs.get('page'), qs.get('size'));
        }
        if (method === 'GET' && path.match(/^\/api\/employees\/(\d+)$/)) {
            const id = path.match(/^\/api\/employees\/(\d+)$/)[1];
            const res = await this.rawFetch('GET', `/api/employee/${id}`);
            return normalizeEmployee(res);
        }
        if (method === 'POST' && (path === '/api/employees' || path === '/api/employees/new')) {
            const res = await this.rawFetch('POST', '/api/employee/new', body);
            return normalizeEmployee(res);
        }
        if ((method === 'PUT' || method === 'POST') && path.match(/^\/api\/employees\/(\d+)(\/edit|\/salary)?$/)) {
            const id = path.match(/^\/api\/employees\/(\d+)/)[1];
            const payload = { ...body };
            if (payload.active !== undefined && payload.isActive === undefined) {
                payload.isActive = payload.active;
            }
            const res = await this.rawFetch('POST', `/api/employee/${id}/edit`, payload);
            return normalizeEmployee(res);
        }

        // 3. 공지사항
        if (method === 'GET' && path === '/api/board/list') {
            const q = qs.get('keyword') || qs.get('q') || '';
            const page = qs.get('page') || 0;
            const size = qs.get('size') || 10;
            const res = await this.rawFetch('GET', this.buildUrl('/api/board/list', { q, page, size }));
            return {
                ...res,
                content: (res.content || []).map(normalizeNotice)
            };
        }
        if (method === 'GET' && path.match(/^\/api\/board\/(\d+)$/)) {
            const id = path.match(/^\/api\/board\/(\d+)$/)[1];
            const res = await this.rawFetch('GET', `/api/board/${id}`);
            return normalizeNotice(res);
        }
        if (method === 'POST' && path === '/api/board/new') {
            const res = await this.rawFetch('POST', '/api/board/new', body);
            if (body && body.pinned && res.noticeId) {
                await this.rawFetch('POST', `/api/board/${res.noticeId}/pin`, { isPinned: true });
            }
            return normalizeNotice(res);
        }
        if ((method === 'PUT' || method === 'POST') && path.match(/^\/api\/board\/(\d+)(\/edit)?$/)) {
            const id = path.match(/^\/api\/board\/(\d+)/)[1];
            const res = await this.rawFetch('POST', `/api/board/${id}/edit`, body);
            if (body && body.pinned !== undefined) {
                await this.rawFetch('POST', `/api/board/${id}/pin`, { isPinned: Boolean(body.pinned) });
            }
            return normalizeNotice(res);
        }
        if ((method === 'PATCH' || method === 'POST') && path.match(/^\/api\/board\/(\d+)\/pin$/)) {
            const id = path.match(/^\/api\/board\/(\d+)\/pin$/)[1];
            const isPinned = body.pinned !== undefined ? body.pinned : body.isPinned;
            return this.rawFetch('POST', `/api/board/${id}/pin`, { isPinned: Boolean(isPinned) });
        }
        if ((method === 'DELETE' && path.match(/^\/api\/board\/(\d+)$/)) || (method === 'POST' && path.match(/^\/api\/board\/(\d+)\/delete$/))) {
            const id = path.match(/^\/api\/board\/(\d+)/)[1];
            return this.rawFetch('POST', `/api/board/${id}/delete`, {});
        }

        // 4. 휴가 / 연차
        if (method === 'GET' && (path === '/api/leave/summary' || path === '/api/leave/balance' || path === '/api/leave/new')) {
            const summary = await this.rawFetch('GET', '/api/leave/my');
            const myRequests = summary.requests || [];
            const pendingDays = myRequests
                .filter(r => r.status === 'PENDING' && r.usesAllowance !== false)
                .reduce((s, r) => s + Number(r.days || 0), 0);
            const grantedDays = summary.totalGrantedDays ?? 0;
            const approvedDays = summary.totalUsedDays ?? 0;
            const remainingDays = summary.remainingDays ?? 0;

            return {
                grantedDays,
                usedDays: approvedDays,
                approvedDays,
                pendingDays,
                remainingDays,
                availableDays: Math.max(0, remainingDays - pendingDays),
                allowances: (summary.allowances || []).map(a => ({
                    grantDate: a.periodStart,
                    expireDate: a.periodEnd,
                    grantedDays: a.grantedDays,
                    usedDays: a.usedDays,
                    remainingDays: a.remainingDays
                })),
                leaveTypes: (summary.leaveTypes || []).map(t => ({
                    id: t.leaveTypeId,
                    code: t.typeName,
                    name: t.typeName,
                    usesAllowance: t.usesAllowance
                }))
            };
        }
        if (method === 'GET' && (path === '/api/leave/list' || path === '/api/leave')) {
            const box = qs.get('box') || 'mine';
            const status = qs.get('status');
            let rawList = [];
            if (box === 'approval') {
                rawList = await this.rawFetch('GET', '/api/leave/approvals');
            } else {
                const res = await this.rawFetch('GET', '/api/leave/my');
                rawList = res.requests || [];
            }
            let mapped = rawList.map(normalizeLeave);
            if (status && status !== 'ALL') {
                mapped = mapped.filter(l => l.status === status);
            }
            return paginateArray(mapped, qs.get('page'), qs.get('size'));
        }
        if (method === 'GET' && path.match(/^\/api\/leave\/(\d+)$/)) {
            const id = Number(path.match(/^\/api\/leave\/(\d+)$/)[1]);
            const [mineRes, approvals] = await Promise.all([
                this.rawFetch('GET', '/api/leave/my').catch(() => ({ requests: [] })),
                this.rawFetch('GET', '/api/leave/approvals').catch(() => [])
            ]);
            const found = [...(mineRes.requests || []), ...(approvals || [])].find(l => Number(l.leaveId) === id);
            return normalizeLeave(found || {});
        }
        if ((method === 'PATCH' || method === 'POST') && path.match(/^\/api\/leave\/(\d+)\/(status|approve|reject)$/)) {
            const m = path.match(/^\/api\/leave\/(\d+)\/(status|approve|reject)$/);
            const id = m[1];
            const action = m[2] === 'status'
                ? (body.decision === 'APPROVED' ? 'approve' : 'reject')
                : m[2];
            return this.rawFetch('POST', `/api/leave/${id}/${action}`, body || {});
        }

        // 5. 비품 & 재고 & 구매 발주
        if (method === 'GET' && (path === '/api/items' || path === '/api/asset/new' || path === '/api/purchase/new')) {
            const lowOnly = qs.get('lowStock') === 'true' || qs.get('lowStockOnly') === 'true';
            const list = await this.rawFetch('GET', this.buildUrl('/api/items', { lowStockOnly: lowOnly }));
            return (list || []).map(normalizeItem);
        }
        if (method === 'GET' && path === '/api/asset/list') {
            const box = qs.get('box') || 'mine';
            const status = qs.get('status');
            const backendUrl = box === 'approval' ? '/api/asset/approvals' : '/api/asset/my';
            const list = await this.rawFetch('GET', backendUrl);
            let mapped = (list || []).map(normalizeAsset);
            if (status && status !== 'ALL') {
                mapped = mapped.filter(a => a.status === status);
            }
            return paginateArray(mapped, qs.get('page'), qs.get('size') || 8);
        }
        if (method === 'GET' && path.match(/^\/api\/asset\/(\d+)$/)) {
            const id = Number(path.match(/^\/api\/asset\/(\d+)$/)[1]);
            const [mine, approvals] = await Promise.all([
                this.rawFetch('GET', '/api/asset/my').catch(() => []),
                this.rawFetch('GET', '/api/asset/approvals').catch(() => [])
            ]);
            const found = [...(mine || []), ...(approvals || [])].find(a => Number(a.assetRequestId) === id);
            return normalizeAsset(found || {});
        }
        if ((method === 'PATCH' || method === 'POST') && path.match(/^\/api\/asset\/(\d+)\/(status|approve|reject)$/)) {
            const m = path.match(/^\/api\/asset\/(\d+)\/(status|approve|reject)$/);
            const id = m[1];
            const action = m[2] === 'status'
                ? (body.decision === 'APPROVED' ? 'approve' : 'reject')
                : m[2];
            return this.rawFetch('POST', `/api/asset/${id}/${action}`, body || {});
        }
        if (method === 'GET' && path === '/api/purchase/list') {
            const status = qs.get('status');
            const receivedMonth = qs.get('receivedMonth');
            const list = await this.rawFetch('GET', '/api/purchase/orders');
            let mapped = (list || []).map(normalizePurchase);
            if (status && status !== 'ALL') {
                mapped = mapped.filter(p => p.status === status);
            }
            if (receivedMonth) {
                mapped = mapped.filter(p => p.receivedAt && p.receivedAt.startsWith(receivedMonth));
            }
            return paginateArray(mapped, qs.get('page'), qs.get('size'));
        }
        if (method === 'GET' && path.match(/^\/api\/purchase\/(\d+)$/)) {
            const id = Number(path.match(/^\/api\/purchase\/(\d+)$/)[1]);
            const list = await this.rawFetch('GET', '/api/purchase/orders');
            const found = (list || []).find(p => Number(p.orderId) === id);
            return normalizePurchase(found || {});
        }
        if (method === 'POST' && (path === '/api/purchase' || path === '/api/purchase/new')) {
            const res = await this.rawFetch('POST', '/api/purchase/orders/new', body);
            return normalizePurchase(res);
        }
        if ((method === 'PATCH' || method === 'POST') && path.match(/^\/api\/purchase\/(\d+)\/(complete|receive)$/)) {
            const id = path.match(/^\/api\/purchase\/(\d+)/)[1];
            return this.rawFetch('POST', `/api/purchase/orders/${id}/receive`, body || {});
        }

        // 6. 세금계산서
        if (method === 'GET' && path === '/api/tax-invoice/list') {
            const status = qs.get('status');
            const list = await this.rawFetch('GET', '/api/finance/tax-invoices');
            let mapped = (list || []).map(normalizeTax);
            if (status) {
                mapped = mapped.filter(t => t.status === status);
            }
            return paginateArray(mapped, qs.get('page'), qs.get('size'));
        }
        if (method === 'GET' && path === '/api/tax-invoice/issue') {
            const ymd = new Date().toISOString().slice(0, 10).replace(/-/g, '');
            return { documentKey: `TAX-${ymd}-${Math.floor(100000 + Math.random() * 900000)}` };
        }
        if (method === 'POST' && path === '/api/tax-invoice/issue') {
            const res = await this.rawFetch('POST', '/api/finance/tax-invoices/issue', body);
            return normalizeTax(res);
        }
        if (method === 'GET' && path.match(/^\/api\/tax-invoice\/(\d+)$/)) {
            const id = path.match(/^\/api\/tax-invoice\/(\d+)$/)[1];
            const res = await this.rawFetch('GET', `/api/finance/tax-invoices/${id}`);
            return normalizeTax(res);
        }
        if (method === 'POST' && path.match(/^\/api\/tax-invoice\/(\d+)\/refresh$/)) {
            const id = path.match(/^\/api\/tax-invoice\/(\d+)\/refresh$/)[1];
            const res = await this.rawFetch('GET', `/api/finance/tax-invoices/${id}`);
            return normalizeTax(res);
        }

        // 7. 권한 및 역할 규칙
        if (method === 'GET' && path === '/api/permissions/rules') {
            const [meta, org] = await Promise.all([
                this.rawFetch('GET', '/api/admin/permissions/meta'),
                this.rawFetch('GET', '/api/org/codes')
            ]);
            return {
                roles: (meta.roles || []).map(r => ({ id: r.roleId, name: r.roleName, code: r.roleCode })),
                departments: (org.departments || []).map(d => ({ id: d.departmentId, name: d.departmentName })),
                grades: (org.grades || []).map(g => ({ id: g.gradeId, name: g.gradeName })),
                titles: (org.titles || []).map(t => ({ id: t.titleId, name: t.titleName })),
                rules: (meta.rules || []).map(r => ({ ...r, id: r.ruleId }))
            };
        }
        if (method === 'POST' && path === '/api/permissions/rules/new') {
            return this.rawFetch('POST', '/api/admin/permissions/rules', body);
        }
        if ((method === 'DELETE' && path.match(/^\/api\/permissions\/rules\/(\d+)$/)) || (method === 'POST' && path.match(/^\/api\/permissions\/rules\/(\d+)\/delete$/))) {
            const id = path.match(/^\/api\/permissions\/rules\/(\d+)/)[1];
            return this.rawFetch('POST', `/api/admin/permissions/rules/${id}/delete`, {});
        }
        if (method === 'GET' && path.match(/^\/api\/permissions\/employees\/(\d+)$/)) {
            const empId = path.match(/^\/api\/permissions\/employees\/(\d+)$/)[1];
            const [empRes, permRes, metaRes] = await Promise.all([
                this.rawFetch('GET', `/api/employee/${empId}`),
                this.rawFetch('GET', `/api/admin/permissions/employee/${empId}`),
                this.rawFetch('GET', '/api/admin/permissions/meta')
            ]);
            const allPermissions = (metaRes.permissions || []).map(p => ({
                id: p.permissionId,
                code: p.permissionCode,
                name: p.permissionName
            }));
            const nameMap = Object.fromEntries(allPermissions.map(p => [p.code, p.name]));

            const effective = Object.entries(permRes.effectivePermissions || {}).map(([code, scope]) => ({
                grantId: null,
                permissionCode: code,
                permissionName: nameMap[code] || code,
                scopeCode: scope,
                sourceDescription: '유효 권한 (역할/규칙/관리자)',
                isManual: false
            }));

            const manual = (permRes.manualGrants || [])
                .filter(g => !g.revokedAt)
                .map(g => ({
                    id: g.grantId,
                    grantId: g.grantId,
                    permissionCode: g.permissionCode,
                    permissionName: g.permissionName,
                    scopeCode: g.scopeCode,
                    sourceDescription: `수동 부여 (${g.grantedByName || '관리자'})`,
                    isManual: true
                }));

            return {
                employee: normalizeEmployee(empRes),
                allPermissions,
                grants: [...effective, ...manual],
                effectivePermissions: [...effective, ...manual]
            };
        }
        if (method === 'POST' && path.match(/^\/api\/permissions\/employees\/(\d+)\/grants$/)) {
            const empId = path.match(/^\/api\/permissions\/employees\/(\d+)\/grants$/)[1];
            return this.rawFetch('POST', '/api/admin/permissions/grant', {
                ...body,
                employeeId: Number(empId)
            });
        }
        if ((method === 'DELETE' || method === 'POST') && path.match(/^\/api\/permissions\/employees\/(\d+)\/grants\/(\d+)(\/revoke)?$/)) {
            const grantId = path.match(/grants\/(\d+)/)[1];
            return this.rawFetch('POST', `/api/admin/permissions/grant/${grantId}/revoke`, {});
        }

        // 나머지 경로(/api/login, /api/logout, /api/leave/new, /api/asset/new 등)는 백엔드와 동일
        return this.rawFetch(method, fullUrl, body);
    },

    get(url, params = {}) {
        return this.request('GET', url, null, params);
    },
    post(url, body = {}) {
        return this.request('POST', url, body);
    },
    put(url, body = {}) {
        return this.request('PUT', url, body);
    },
    patch(url, body = {}) {
        return this.request('PATCH', url, body);
    },
    delete(url) {
        return this.request('DELETE', url);
    },

    async downloadExcel(url, params = {}) {
        // 1. 프론트 호출 URL을 백엔드 실제 엑셀 API 경로로 매핑 (필요 시 백엔드 컨트롤러 경로에 맞게 수정)
        const routeMap = {
            '/api/employees/excel': '/api/employee/excel',
            '/api/tax-invoice/excel': '/api/finance/tax-invoices/excel',
            '/api/purchase/excel': '/api/purchase/orders/excel'
            // '/api/board/excel', '/api/leave/excel', '/api/asset/excel', '/api/items/excel', '/api/permissions/...' 등은 동일하면 그대로 사용
        };
        const mappedPath = routeMap[url] || url;
        const fullUrl = this.buildUrl(mappedPath, params);
        const targetUrl = fullUrl.startsWith('http') ? fullUrl : `${API_BASE_URL}${fullUrl}`;

        try {
            // 2. 반드시 responseType: 'blob' 설정 (미설정 시 엑셀 바이너리가 깨짐)
            const response = await axios.get(targetUrl, {
                responseType: 'blob',
                withCredentials: true
            });

            // 3. 백엔드 Content-Disposition 헤더에서 파일명 추출 (없으면 기본값 사용)
            let fileName = 'erp_export.xlsx';
            const disposition = response.headers['content-disposition'];
            if (disposition) {
                const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i);
                const plainMatch = disposition.match(/filename="?([^";]+)"?/i);
                if (utf8Match && utf8Match[1]) {
                    fileName = decodeURIComponent(utf8Match[1]);
                } else if (plainMatch && plainMatch[1]) {
                    fileName = plainMatch[1];
                }
            }

            // 4. 브라우저 다운로드 트리거
            const blob = new Blob([response.data], {
                type: response.headers['content-type'] || 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
            });
            const downloadUrl = window.URL.createObjectURL(blob);
            const link = document.createElement('a');
            link.href = downloadUrl;
            link.download = fileName;
            document.body.appendChild(link);
            link.click();
            link.remove();
            window.URL.revokeObjectURL(downloadUrl);
        } catch (error) {
            const status = error.response?.status;
            if (status === 401) {
                alert('세션이 만료되었습니다. 다시 로그인해주세요.');
                window.location.href = '/login';
                return;
            }
            if (status === 403) {
                alert('엑셀 다운로드 권한이 없습니다.');
                return;
            }
            // 서버가 에러 메시지를 JSON(Blob 형태)으로 내려준 경우 텍스트로 파싱해서 출력
            if (error.response?.data instanceof Blob) {
                const text = await error.response.data.text();
                try {
                    const errJson = JSON.parse(text);
                    alert(errJson.message || '엑셀 다운로드 중 오류가 발생했습니다.');
                    return;
                } catch (_) {}
            }
            alert('엑셀 다운로드 중 오류가 발생했습니다.');
        }
    }
};

window.api = api;
window.erpApi = api;