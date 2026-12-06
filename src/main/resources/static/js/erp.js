window.erpUI = {
    // HTML 특수문자 이스케이프 (XSS 방지)
    escapeHtml(str) {
        if (str === null || str === undefined) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    },

    // 상태 코드별 무채색 톤다운 뱃지 렌더링 (ui_ux.md 규격)
    renderBadge(status) {
        const map = {
            PENDING: { label: 'PENDING', cls: 'badge-pending' },
            APPROVED: { label: 'APPROVED', cls: 'badge-approved' },
            REJECTED: { label: 'REJECTED', cls: 'badge-rejected' },
            COMPLETED: { label: 'COMPLETED', cls: 'badge-approved' },
            REQUESTED: { label: 'REQUESTED', cls: 'badge-pending' },
            ISSUED: { label: 'ISSUED', cls: 'badge-approved' },
            FAILED: { label: 'FAILED', cls: 'badge-rejected' },
            UNKNOWN: { label: 'UNKNOWN', cls: 'badge-pending' },
            LOW: { label: 'LOW', cls: 'badge-low' }
        };
        const info = map[status] || { label: this.escapeHtml(status || '-'), cls: 'badge-pending' };
        return `<span class="badge ${info.cls}">${info.label}</span>`;
    },

    // 표준 페이지네이션 렌더링 (« ‹ 1 2 3 › »)
    renderPagination(containerId, currentPage, totalPages, onPageChange) {
        const el = document.getElementById(containerId);
        if (!el) return;
        const safeTotal = Math.max(1, totalPages || 1);

        const items = [];
        const addBtn = (label, page, disabled, active = false) => {
            items.push(`
                <li class="page-item ${disabled ? 'disabled' : ''} ${active ? 'active' : ''}">
                    <a class="page-link" href="#" data-page="${page}">${label}</a>
                </li>
            `);
        };

        addBtn('&laquo;', 0, currentPage === 0);
        addBtn('&lsaquo;', Math.max(0, currentPage - 1), currentPage === 0);

        const start = Math.max(0, currentPage - 2);
        const end = Math.min(safeTotal - 1, start + 4);
        for (let p = start; p <= end; p++) {
            addBtn(String(p + 1), p, false, p === currentPage);
        }

        addBtn('&rsaquo;', Math.min(safeTotal - 1, currentPage + 1), currentPage >= safeTotal - 1);
        addBtn('&raquo;', safeTotal - 1, currentPage >= safeTotal - 1);

        el.innerHTML = `<ul class="pagination pagination-sm pagination-enterprise justify-content-center mb-0">${items.join('')}</ul>`;
        el.querySelectorAll('a.page-link').forEach(a => {
            a.addEventListener('click', (e) => {
                e.preventDefault();
                const li = a.parentElement;
                if (li.classList.contains('disabled') || li.classList.contains('active')) return;
                onPageChange(Number(a.dataset.page));
            });
        });
    },

    // 권한 기반 UI 요소 제어 (권한 목록 배열 전달 시 미보유 요소 숨김)
    applyRbac(permissions = []) {
        if (!Array.isArray(permissions) || permissions.length === 0) return;
        const permSet = new Set(permissions);
        document.querySelectorAll('[data-req-perm]').forEach(el => {
            const req = el.getAttribute('data-req-perm');
            if (req && !permSet.has(req)) {
                el.classList.add('d-none');
            }
        });
        const adminGroup = document.getElementById('sidebarAdminGroup');
        if (adminGroup) {
            const visibleLinks = adminGroup.querySelectorAll('.menu-link:not(.d-none)');
            if (visibleLinks.length === 0) {
                adminGroup.classList.add('d-none');
            }
        }
    }
};

document.addEventListener('DOMContentLoaded', async () => {
    // 1. 현재 URL 경로 기준 사이드바 메뉴 활성화 (.menu-link)
    const currentPath = window.location.pathname;
    document.querySelectorAll('.erp-sidebar .menu-link').forEach((link) => {
        const href = link.getAttribute('href');
        if (!href) return;
        const baseHref = href.split('?')[0];
        if (baseHref === '/' && currentPath === '/') {
            link.classList.add('active');
        } else if (baseHref !== '/' && (
            currentPath === baseHref ||
            currentPath.startsWith(baseHref + '/') ||
            (baseHref.endsWith('/list') && currentPath.startsWith(baseHref.replace('/list', '')))
        )) {
            link.classList.add('active');
        }
    });

    // 2. 상단바 로그인 사용자 정보 로드
    const userInfoEl = document.getElementById('topbarUserInfo');
    const userEmpNoEl = document.getElementById('topbarUserEmpNo');
    if (userInfoEl && typeof api !== 'undefined') {
        try {
            const me = await api.get('/api/mypage');
            if (me && me.employeeName) {
                userInfoEl.textContent = `${me.employeeName} (${me.teamName || me.departmentName || '-'} / ${me.gradeName || '-'})`;
                if (userEmpNoEl) userEmpNoEl.textContent = `사번 : ${me.employeeNumber || '-'}`;
                if (me.permissions) {
                    erpUI.applyRbac(me.permissions);
                    const observer = new MutationObserver(changes => {
                        if (changes.some(c => c.addedNodes.length)) erpUI.applyRbac(me.permissions);
                    });
                    observer.observe(document.body, {childList: true, subtree: true});
                }
            }
        } catch (e) {
            // 비인증 경로 예외 무시
        }
    }

    // 3. 로그아웃 버튼 처리
    const btnLogout = document.getElementById('btnLogout');
    if (btnLogout && typeof api !== 'undefined') {
        btnLogout.addEventListener('click', async () => {
            if (!window.confirm('로그아웃 하시겠습니까?')) return;
            try {
                await api.post('/api/logout');
            } finally {
                window.location.href = '/login';
            }
        });
    }

    // 4. 부서 선택 시 해당 부서의 팀 옵션만 필터링
    const deptSelect = document.querySelector('[data-dept-select]');
    const teamSelect = document.querySelector('[data-team-select]');
    if (deptSelect && teamSelect) {
        const filterTeams = () => {
            const selectedDept = deptSelect.value;
            Array.from(teamSelect.options).forEach((opt) => {
                if (!opt.value) return;
                const optDept = opt.getAttribute('data-dept-id');
                const visible = !selectedDept || optDept === selectedDept;
                opt.hidden = !visible;
                if (!visible && opt.selected) {
                    teamSelect.value = '';
                }
            });
        };
        deptSelect.addEventListener('change', filterTeams);
        filterTeams();
    }
});