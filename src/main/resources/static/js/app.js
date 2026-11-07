/**
 * QUICK HELP — FULL-STACK FRONTEND APPLICATION CONTROLLER
 * Connects Public Website, Citizen Portal, Assistant Workspace, and Admin Panel
 * to Spring Boot REST APIs.
 */

const QH = {
    token: localStorage.getItem('qh_token') || null,
    user: JSON.parse(localStorage.getItem('qh_user') || 'null'),
    services: [],
    approvedAssistants: [],
    citizenBookings: [],
    assistantBookings: [],
    notifications: [],
    unreadCount: 0,
    currentTab: 'overview',
    bookingFilter: 'ALL',

    // 7-Step Booking Wizard State
    wizard: {
        step: 1,
        serviceCategoryId: null,
        subService: '',
        serviceDescription: '',
        bookingDate: '',
        bookingTime: '10:00',
        location: '',
        instructions: '',
        durationHours: 2,
        preferredAssistantId: '',
        paymentMethod: 'CASH_AFTER_SERVICE',
        createdBooking: null
    },

    async init() {
        await this.loadPublicServices();
        await this.loadPublicTestimonials();
        await this.loadApprovedAssistants();

        // Set default tomorrow date in wizard
        const tomorrow = new Date();
        tomorrow.setDate(tomorrow.getDate() + 1);
        this.wizard.bookingDate = tomorrow.toISOString().split('T')[0];

        if (this.token && this.user) {
            try {
                const profile = await this.api('/api/auth/profile');
                this.user = profile;
                localStorage.setItem('qh_user', JSON.stringify(profile));
                this.updateNavbarAuthUI();
                await this.refreshNotificationsBadge();
            } catch (e) {
                this.clearSession();
            }
        } else {
            this.updateNavbarAuthUI();
        }
    },

    // =========================================================================
    // API HELPER & UTILITIES
    // =========================================================================
    async api(url, options = {}) {
        const headers = options.headers || {};
        if (!(options.body instanceof FormData) && !headers['Content-Type']) {
            headers['Content-Type'] = 'application/json';
        }
        if (this.token) {
            headers['Authorization'] = `Bearer ${this.token}`;
        }
        const response = await fetch(url, { ...options, headers });
        let data = null;
        const contentType = response.headers.get('content-type') || '';
        if (contentType.includes('application/json')) {
            data = await response.json();
        }
        if (!response.ok) {
            const msg = (data && data.message) ? data.message : `Request failed (${response.status})`;
            throw new Error(msg);
        }
        return data;
    },

    escapeHtml(str) {
        if (str === null || str === undefined) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#039;');
    },

    toast(message, type = 'info') {
        const container = document.getElementById('qhToastContainer');
        if (!container) return;
        const el = document.createElement('div');
        el.className = `qh-toast ${type}`;
        const iconMap = {
            success: 'bi-check-circle-fill text-success',
            error: 'bi-exclamation-triangle-fill text-danger',
            warning: 'bi-exclamation-circle-fill text-warning',
            info: 'bi-info-circle-fill text-primary'
        };
        el.innerHTML = `
            <div class="d-flex gap-2 align-items-start">
                <i class="bi ${iconMap[type] || iconMap.info} fs-5"></i>
                <div class="small fw-semibold">${this.escapeHtml(message)}</div>
            </div>
            <button type="button" class="btn-close btn-sm" aria-label="Close"></button>
        `;
        el.querySelector('button').onclick = () => el.remove();
        container.appendChild(el);
        setTimeout(() => { if (el.parentNode) el.remove(); }, 5000);
    },

    setFontSize(mode) {
        const root = document.documentElement;
        root.classList.remove('font-large', 'font-xlarge');
        if (mode === 'large') root.classList.add('font-large');
        if (mode === 'xlarge') root.classList.add('font-xlarge');
        this.toast(`Text size set to ${mode.toUpperCase()} for comfortable reading.`, 'info');
    },

    // =========================================================================
    // NAVIGATION & VIEW SWITCHING
    // =========================================================================
    showView(viewName) {
        ['landing', 'login', 'register', 'dashboard'].forEach(v => {
            const el = document.getElementById(`view-${v}`);
            if (el) el.classList.toggle('d-none', v !== viewName);
        });
        const pubNav = document.getElementById('publicNavLinks');
        if (pubNav) {
            pubNav.classList.toggle('d-lg-flex', viewName === 'landing');
            pubNav.classList.toggle('d-none', viewName !== 'landing');
        }
        window.scrollTo({ top: 0, behavior: 'smooth' });
    },

    navigateSection(sectionId) {
        this.showView('landing');
        setTimeout(() => {
            const sec = document.getElementById(sectionId);
            if (sec) sec.scrollIntoView({ behavior: 'smooth' });
        }, 80);
    },

    updateNavbarAuthUI() {
        const guest = document.getElementById('navGuestActions');
        const auth = document.getElementById('navUserActions');
        const label = document.getElementById('navDashboardBtnLabel');
        if (this.token && this.user) {
            guest.classList.add('d-none');
            guest.classList.remove('d-flex');
            auth.classList.remove('d-none');
            auth.classList.add('d-flex');
            label.textContent = `${this.user.role} Portal`;
        } else {
            guest.classList.remove('d-none');
            guest.classList.add('d-flex');
            auth.classList.add('d-none');
            auth.classList.remove('d-flex');
        }
    },

    handleBookCTA(preselectedCategoryId = null) {
        if (preselectedCategoryId) {
            this.wizard.serviceCategoryId = preselectedCategoryId;
            this.wizard.step = 2;
        } else {
            this.wizard.step = 1;
        }
        if (!this.token || !this.user) {
            this.toast('Please sign in or register as a Citizen to book assistance.', 'info');
            this.showView('login');
            return;
        }
        if (this.user.role === 'CITIZEN') {
            this.goToMyDashboard('book');
        } else {
            this.goToMyDashboard('overview');
        }
    },

    openRegisterWithRole(role) {
        this.showView('register');
        const citizenRadio = document.getElementById('roleCitizen');
        const assistantRadio = document.getElementById('roleAssistant');
        if (role === 'ASSISTANT' && assistantRadio) {
            assistantRadio.checked = true;
        } else if (citizenRadio) {
            citizenRadio.checked = true;
        }
        this.toggleRegisterRoleFields();
    },

    // =========================================================================
    // PUBLIC SERVICES & TESTIMONIALS
    // =========================================================================
    async loadPublicServices() {
        try {
            this.services = await this.api('/api/services');
            if (this.services.length > 0 && !this.wizard.serviceCategoryId) {
                this.wizard.serviceCategoryId = this.services[0].id;
            }
            this.renderPublicServices();
        } catch (e) {
            console.error('Could not load services', e);
        }
    },

    renderPublicServices() {
        const grid = document.getElementById('publicServicesGrid');
        if (!grid) return;
        if (!this.services || this.services.length === 0) {
            grid.innerHTML = `<div class="col-12 text-center text-muted py-4">No service categories available.</div>`;
            return;
        }
        grid.innerHTML = this.services.map((s, idx) => `
            <div class="col-md-6 col-lg-4">
                <div class="qh-card qh-card-hover d-flex flex-column justify-content-between">
                    <div>
                        <div class="d-flex justify-content-between align-items-start">
                            <div class="qh-service-icon ${idx % 2 === 1 ? 'teal' : ''}">
                                <i class="bi ${this.escapeHtml(s.iconName || 'bi-shield-check')}"></i>
                            </div>
                            <span class="badge bg-success-subtle text-success fw-bold px-3 py-2 rounded-pill">
                                ₹${s.hourlyRate}/hour
                            </span>
                        </div>
                        <h4 class="mb-2">${this.escapeHtml(s.name)}</h4>
                        <p class="text-muted small mb-3">${this.escapeHtml(s.description)}</p>
                    </div>
                    <div class="d-flex gap-2 pt-2 border-top">
                        <button class="btn-qh-primary btn-sm flex-grow-1" onclick="QH.handleBookCTA(${s.id})">
                            <i class="bi bi-calendar-plus"></i> Book Assistance
                        </button>
                        <button class="btn-qh-outline btn-sm" onclick="QH.openServiceDetailModal(${s.id})">
                            Learn More
                        </button>
                    </div>
                </div>
            </div>
        `).join('');
    },

    openServiceDetailModal(serviceId) {
        const s = this.services.find(item => item.id === serviceId);
        if (!s) return;
        document.getElementById('serviceDetailModalTitle').textContent = s.name;
        const tasks = (s.subServices || '').split(',').map(t => t.trim()).filter(Boolean);
        document.getElementById('serviceDetailModalBody').innerHTML = `
            <div class="mb-3">
                <span class="badge bg-primary-subtle text-primary mb-2">Standard Rate: ₹${s.hourlyRate} / hour</span>
                <p class="text-muted mb-0">${this.escapeHtml(s.description)}</p>
            </div>
            <h6 class="fw-bold text-navy mb-2">Covered Assistance Tasks:</h6>
            <ul class="list-group list-group-flush mb-3">
                ${tasks.map(t => `<li class="list-group-item px-0"><i class="bi bi-check2-circle text-teal me-2"></i>${this.escapeHtml(t)}</li>`).join('')}
            </ul>
            ${s.safetyNotice ? `
                <div class="qh-safety-alert small mb-3">
                    <i class="bi bi-shield-exclamation me-1"></i> ${this.escapeHtml(s.safetyNotice)}
                </div>
            ` : ''}
            <div class="d-flex justify-content-end gap-2">
                <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">Close</button>
                <button type="button" class="btn-qh-primary" data-bs-dismiss="modal" onclick="QH.handleBookCTA(${s.id})">
                    <i class="bi bi-calendar2-check"></i> Book This Service
                </button>
            </div>
        `;
        new bootstrap.Modal(document.getElementById('serviceDetailModal')).show();
    },

    async loadPublicTestimonials() {
        const grid = document.getElementById('publicTestimonialsGrid');
        if (!grid) return;
        try {
            const reviews = await this.api('/api/reviews/public');
            if (!reviews || reviews.length === 0) {
                grid.innerHTML = `<div class="col-12 text-center text-muted">No reviews submitted yet.</div>`;
                return;
            }
            grid.innerHTML = reviews.map(r => `
                <div class="col-md-6">
                    <div class="qh-card">
                        <div class="d-flex justify-content-between align-items-center mb-2">
                            <div class="text-warning fs-5">${'★'.repeat(r.rating)}${'☆'.repeat(5 - r.rating)}</div>
                            <span class="badge bg-light text-navy border">${this.escapeHtml(r.serviceCategoryName || 'Public Service')}</span>
                        </div>
                        <p class="fst-italic text-dark mb-3">"${this.escapeHtml(r.feedback)}"</p>
                        <div class="d-flex justify-content-between align-items-center small text-muted border-top pt-2">
                            <span><strong class="text-navy">${this.escapeHtml(r.citizenName)}</strong> (Verified Citizen)</span>
                            <span>Assisted by: <strong>${this.escapeHtml(r.assistantName)}</strong></span>
                        </div>
                    </div>
                </div>
            `).join('');
        } catch (e) {
            console.error(e);
        }
    },

    async loadApprovedAssistants() {
        try {
            this.approvedAssistants = await this.api('/api/assistants/approved');
        } catch (e) {
            this.approvedAssistants = [];
        }
    },

    submitContactForm(event) {
        event.preventDefault();
        const name = document.getElementById('contactName').value;
        this.toast(`Thank you, ${name}! Your message has been received by the Quick Help Support Desk.`, 'success');
        event.target.reset();
    },

    // =========================================================================
    // AUTHENTICATION (LOGIN, REGISTER, LOGOUT)
    // =========================================================================
    fillDemoCredentials(email, password) {
        document.getElementById('loginEmail').value = email;
        document.getElementById('loginPassword').value = password;
        this.toast(`Filled demo credentials for ${email}. Click Sign In!`, 'info');
    },

    togglePasswordVisibility(inputId, btn) {
        const input = document.getElementById(inputId);
        if (!input) return;
        const isPwd = input.type === 'password';
        input.type = isPwd ? 'text' : 'password';
        btn.innerHTML = `<i class="bi ${isPwd ? 'bi-eye-slash' : 'bi-eye'}"></i>`;
    },

    toggleRegisterRoleFields() {
        const isAssistant = document.getElementById('roleAssistant')?.checked;
        document.getElementById('regCitizenFields')?.classList.toggle('d-none', isAssistant);
        document.getElementById('regAssistantFields')?.classList.toggle('d-none', !isAssistant);
    },

    updatePasswordStrength(pwd) {
        const bar = document.getElementById('regPasswordStrengthBar');
        const txt = document.getElementById('regPasswordStrengthText');
        if (!bar || !txt) return;
        let score = 0;
        if (pwd.length >= 6) score += 35;
        if (pwd.length >= 10) score += 25;
        if (/[A-Z]/.test(pwd) && /[0-9]/.test(pwd)) score += 25;
        if (/[^A-Za-z0-9]/.test(pwd)) score += 15;

        bar.style.width = `${score}%`;
        if (score < 40) {
            bar.style.backgroundColor = '#DC2626';
            txt.textContent = 'Weak password — add numbers and uppercase letters.';
        } else if (score < 75) {
            bar.style.backgroundColor = '#F59E0B';
            txt.textContent = 'Moderate password strength.';
        } else {
            bar.style.backgroundColor = '#16A34A';
            txt.textContent = 'Strong, secure password!';
        }
    },

    async handleLogin(event) {
        event.preventDefault();
        const errBox = document.getElementById('loginErrorAlert');
        const btn = document.getElementById('loginSubmitBtn');
        errBox.classList.add('d-none');
        btn.disabled = true;
        btn.innerHTML = `<span class="spinner-border spinner-border-sm me-2"></span>Signing In...`;

        try {
            const payload = {
                email: document.getElementById('loginEmail').value.trim(),
                password: document.getElementById('loginPassword').value
            };
            const res = await this.api('/api/auth/login', {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            this.saveSession(res.token, res.user);
            this.toast(`Welcome back, ${res.user.fullName}!`, 'success');
            await this.goToMyDashboard('overview');
        } catch (err) {
            errBox.textContent = err.message;
            errBox.classList.remove('d-none');
        } finally {
            btn.disabled = false;
            btn.innerHTML = `<i class="bi bi-box-arrow-in-right"></i> Sign In`;
        }
    },

    async handleRegister(event) {
        event.preventDefault();
        const errBox = document.getElementById('registerErrorAlert');
        const btn = document.getElementById('registerSubmitBtn');
        errBox.classList.add('d-none');

        const password = document.getElementById('regPassword').value;
        const confirmPassword = document.getElementById('regConfirmPassword').value;
        if (password !== confirmPassword) {
            errBox.textContent = 'Passwords do not match. Please check and try again.';
            errBox.classList.remove('d-none');
            return;
        }

        const role = document.getElementById('roleAssistant')?.checked ? 'ASSISTANT' : 'CITIZEN';
        btn.disabled = true;
        btn.innerHTML = `<span class="spinner-border spinner-border-sm me-2"></span>Creating Account...`;

        try {
            const payload = {
                fullName: document.getElementById('regFullName').value.trim(),
                email: document.getElementById('regEmail').value.trim(),
                phone: document.getElementById('regPhone').value.trim(),
                address: document.getElementById('regAddress').value.trim(),
                password: password,
                role: role,
                age: document.getElementById('regAge').value ? parseInt(document.getElementById('regAge').value, 10) : null,
                preferredLanguage: document.getElementById('regPreferredLang').value.trim(),
                accessibilityNotes: document.getElementById('regAccessibility').value.trim(),
                skills: document.getElementById('regSkills').value.trim(),
                experience: document.getElementById('regExperience').value.trim(),
                languages: document.getElementById('regLanguages').value.trim(),
                availability: document.getElementById('regAvailability').value.trim()
            };

            const res = await this.api('/api/auth/register', {
                method: 'POST',
                body: JSON.stringify(payload)
            });

            this.saveSession(res.token, res.user);
            this.toast('Account created successfully!', 'success');
            event.target.reset();
            await this.goToMyDashboard('overview');
        } catch (err) {
            errBox.textContent = err.message;
            errBox.classList.remove('d-none');
        } finally {
            btn.disabled = false;
            btn.innerHTML = `<i class="bi bi-person-check-fill"></i> Create Account`;
        }
    },

    saveSession(token, user) {
        this.token = token;
        this.user = user;
        localStorage.setItem('qh_token', token);
        localStorage.setItem('qh_user', JSON.stringify(user));
        this.updateNavbarAuthUI();
    },

    clearSession() {
        this.token = null;
        this.user = null;
        localStorage.removeItem('qh_token');
        localStorage.removeItem('qh_user');
        this.updateNavbarAuthUI();
    },

    logout() {
        this.clearSession();
        this.showView('landing');
        this.toast('You have been logged out safely.', 'info');
    },

    // =========================================================================
    // ROLE WORKSPACE & DASHBOARD DISPATCHER
    // =========================================================================
    async goToMyDashboard(tab = 'overview') {
        if (!this.token || !this.user) {
            this.showView('login');
            return;
        }
        // Refresh profile & notifications
        try {
            this.user = await this.api('/api/auth/profile');
            localStorage.setItem('qh_user', JSON.stringify(this.user));
        } catch (e) { /* keep cached */ }
        await this.refreshNotificationsBadge();

        this.showView('dashboard');
        this.renderSidebar();
        await this.switchTab(tab);
    },

    async openNotificationsView() {
        await this.goToMyDashboard('notifications');
    },

    async refreshNotificationsBadge() {
        if (!this.token) return;
        try {
            const data = await this.api('/api/notifications');
            this.notifications = data.notifications || [];
            this.unreadCount = data.unreadCount || 0;

            const navBadge = document.getElementById('navUnreadBadge');
            const topBadge = document.getElementById('topbarUnreadCount');
            if (navBadge) {
                navBadge.textContent = this.unreadCount;
                navBadge.classList.toggle('d-none', this.unreadCount === 0);
            }
            if (topBadge) {
                topBadge.textContent = this.unreadCount;
                topBadge.classList.toggle('d-none', this.unreadCount === 0);
            }
        } catch (e) {
            console.error(e);
        }
    },

    renderSidebar() {
        const role = this.user.role;
        document.getElementById('sidebarRoleLabel').textContent = `${role} WORKSPACE`;
        document.getElementById('sidebarUserName').textContent = this.user.fullName;
        document.getElementById('sidebarUserEmail').textContent = this.user.email;
        document.getElementById('dashboardWelcomeTitle').textContent = `Welcome back, ${this.user.fullName}`;

        const topCTA = document.getElementById('topbarQuickAction');
        if (role === 'CITIZEN') {
            document.getElementById('dashboardSubtitle').textContent = 'Browse public services, book verified assistants at ₹60/hr, and track your sessions.';
            topCTA.innerHTML = `<button class="btn-qh-primary py-2 px-3" onclick="QH.switchTab('book')"><i class="bi bi-calendar-plus"></i> Book Assistance</button>`;
        } else if (role === 'ASSISTANT') {
            document.getElementById('dashboardSubtitle').textContent = `Verification Status: ${this.user.verificationStatus || 'PENDING'} • Standard Rate: ₹60/hr`;
            topCTA.innerHTML = `<button class="btn-qh-teal py-2 px-3" onclick="QH.switchTab('application')"><i class="bi bi-toggle-on"></i> Availability & Application</button>`;
        } else {
            document.getElementById('dashboardSubtitle').textContent = 'Platform Administration, Assistant Approvals, Service Pricing & Security Audit.';
            topCTA.innerHTML = `<button class="btn-qh-navy py-2 px-3" onclick="QH.switchTab('assistants')"><i class="bi bi-person-check"></i> Review Applications</button>`;
        }

        const itemsByRole = {
            CITIZEN: [
                { id: 'overview', icon: 'bi-grid-1x2-fill', label: 'Overview' },
                { id: 'book', icon: 'bi-calendar2-plus-fill', label: 'Book Assistance' },
                { id: 'bookings', icon: 'bi-journal-bookmark-fill', label: 'My Bookings' },
                { id: 'reviews', icon: 'bi-star-fill', label: 'Reviews & Feedback' },
                { id: 'notifications', icon: 'bi-bell-fill', label: 'Notifications' },
                { id: 'profile', icon: 'bi-person-gear', label: 'Profile & Password' },
                { id: 'help', icon: 'bi-life-preserver', label: 'Help & Safety Rules' }
            ],
            ASSISTANT: [
                { id: 'overview', icon: 'bi-grid-1x2-fill', label: 'Overview' },
                { id: 'requests', icon: 'bi-inbox-fill', label: 'Booking Requests' },
                { id: 'assigned', icon: 'bi-calendar-check-fill', label: 'Assigned & Active' },
                { id: 'earnings', icon: 'bi-cash-stack', label: 'Completed & Earnings' },
                { id: 'application', icon: 'bi-person-vcard-fill', label: 'Application & Availability' },
                { id: 'notifications', icon: 'bi-bell-fill', label: 'Notifications' },
                { id: 'profile', icon: 'bi-person-gear', label: 'Profile & Password' }
            ],
            ADMIN: [
                { id: 'overview', icon: 'bi-speedometer2', label: 'Dashboard Overview' },
                { id: 'assistants', icon: 'bi-person-badge-fill', label: 'Assistants & Approvals' },
                { id: 'citizens', icon: 'bi-people-fill', label: 'Manage Citizens' },
                { id: 'services', icon: 'bi-collection-fill', label: 'Service Categories' },
                { id: 'bookings', icon: 'bi-calendar3', label: 'Manage Bookings' },
                { id: 'payments', icon: 'bi-credit-card-2-front-fill', label: 'Payments Tracking' },
                { id: 'reviews', icon: 'bi-chat-left-quote-fill', label: 'Reviews & Complaints' },
                { id: 'logs', icon: 'bi-shield-check', label: 'Activity Logs' },
                { id: 'profile', icon: 'bi-person-gear', label: 'Admin Profile' }
            ]
        };

        const navList = document.getElementById('sidebarNavList');
        const items = itemsByRole[role] || itemsByRole.CITIZEN;
        navList.innerHTML = items.map(item => `
            <li>
                <button class="qh-sidebar-btn ${this.currentTab === item.id ? 'active' : ''}"
                        id="sidebtn-${item.id}"
                        onclick="QH.switchTab('${item.id}')">
                    <i class="bi ${item.icon}"></i>
                    <span>${item.label}</span>
                </button>
            </li>
        `).join('');
    },

    async switchTab(tabId) {
        this.currentTab = tabId;
        document.querySelectorAll('.qh-sidebar-btn').forEach(btn => btn.classList.remove('active'));
        const activeBtn = document.getElementById(`sidebtn-${tabId}`);
        if (activeBtn) activeBtn.classList.add('active');

        const container = document.getElementById('dashboardTabContent');
        container.innerHTML = `<div class="text-center py-5"><div class="spinner-border text-primary"></div><p class="text-muted mt-2">Loading workspace data...</p></div>`;

        const role = this.user.role;
        if (tabId === 'notifications') {
            await this.renderNotificationsTab(container);
            return;
        }
        if (tabId === 'profile') {
            this.renderProfileTab(container);
            return;
        }

        if (role === 'CITIZEN') {
            await this.renderCitizenTab(tabId, container);
        } else if (role === 'ASSISTANT') {
            await this.renderAssistantTab(tabId, container);
        } else if (role === 'ADMIN') {
            await this.renderAdminTab(tabId, container);
        }
    },

    // =========================================================================
    // CITIZEN PORTAL TABS & 7-STEP BOOKING WIZARD
    // =========================================================================
    async renderCitizenTab(tabId, container) {
        await this.loadPublicServices();
        this.citizenBookings = await this.api('/api/bookings/citizen');

        if (tabId === 'overview') {
            const active = this.citizenBookings.filter(b => ['PENDING', 'ACCEPTED', 'IN_PROGRESS'].includes(b.status));
            const completed = this.citizenBookings.filter(b => b.status === 'COMPLETED');
            const pending = this.citizenBookings.filter(b => b.status === 'PENDING');
            const totalSpent = completed.reduce((acc, b) => acc + Number(b.totalAmount || 0), 0);

            container.innerHTML = `
                <div class="row g-3 mb-4">
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Active Bookings</div>
                                <div class="qh-stat-value">${active.length}</div>
                            </div>
                            <div class="qh-stat-icon bg-primary-subtle text-primary"><i class="bi bi-calendar-event"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Completed Services</div>
                                <div class="qh-stat-value">${completed.length}</div>
                            </div>
                            <div class="qh-stat-icon bg-success-subtle text-success"><i class="bi bi-check2-all"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Pending Requests</div>
                                <div class="qh-stat-value">${pending.length}</div>
                            </div>
                            <div class="qh-stat-icon bg-warning-subtle text-warning"><i class="bi bi-hourglass-split"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Completed Charges</div>
                                <div class="qh-stat-value">₹${totalSpent}</div>
                            </div>
                            <div class="qh-stat-icon bg-info-subtle text-teal"><i class="bi bi-currency-rupee"></i></div>
                        </div>
                    </div>
                </div>

                <!-- Popular Services Quick Book -->
                <div class="qh-card mb-4">
                    <div class="d-flex justify-content-between align-items-center mb-3">
                        <h5 class="mb-0"><i class="bi bi-stars text-teal me-2"></i>Available Assistance Services (₹60/Hour)</h5>
                        <button class="btn-qh-primary btn-sm" onclick="QH.switchTab('book')">Open 7-Step Booking Wizard</button>
                    </div>
                    <div class="row g-3">
                        ${this.services.map(s => `
                            <div class="col-md-4">
                                <div class="p-3 border rounded-3 bg-light h-100 d-flex flex-column justify-content-between">
                                    <div>
                                        <div class="d-flex justify-content-between">
                                            <strong class="text-navy">${this.escapeHtml(s.name)}</strong>
                                            <span class="badge bg-success">₹${s.hourlyRate}/hr</span>
                                        </div>
                                        <p class="small text-muted mt-1 mb-2">${this.escapeHtml(s.description)}</p>
                                    </div>
                                    <button class="btn btn-sm btn-outline-primary fw-semibold w-100"
                                            onclick="QH.startWizardWithCategory(${s.id})">
                                        Book ${this.escapeHtml(s.name)}
                                    </button>
                                </div>
                            </div>
                        `).join('')}
                    </div>
                </div>

                <!-- Upcoming & Active Bookings -->
                <div class="qh-card">
                    <div class="d-flex justify-content-between align-items-center mb-3">
                        <h5 class="mb-0"><i class="bi bi-clock-history text-blue me-2"></i>Recent & Active Bookings</h5>
                        <button class="btn btn-sm btn-link fw-bold text-decoration-none" onclick="QH.switchTab('bookings')">View All Bookings &rarr;</button>
                    </div>
                    ${this.renderBookingCardsList(this.citizenBookings.slice(0, 4), 'CITIZEN')}
                </div>
            `;
        } else if (tabId === 'book') {
            await this.loadApprovedAssistants();
            this.renderBookingWizard(container);
        } else if (tabId === 'bookings') {
            this.renderCitizenBookingsTab(container);
        } else if (tabId === 'reviews') {
            await this.renderCitizenReviewsTab(container);
        } else if (tabId === 'help') {
            this.renderCitizenHelpTab(container);
        }
    },

    startWizardWithCategory(catId) {
        this.wizard.serviceCategoryId = catId;
        this.wizard.step = 2;
        this.wizard.createdBooking = null;
        this.switchTab('book');
    },

    renderBookingWizard(container) {
        const w = this.wizard;
        const selectedCategory = this.services.find(s => s.id === Number(w.serviceCategoryId)) || this.services[0];
        if (selectedCategory && !w.serviceCategoryId) {
            w.serviceCategoryId = selectedCategory.id;
        }
        const hourlyRate = selectedCategory ? Number(selectedCategory.hourlyRate || 60) : 60;
        const estimatedTotal = hourlyRate * Number(w.durationHours || 1);
        const subServicesList = selectedCategory && selectedCategory.subServices
            ? selectedCategory.subServices.split(',').map(x => x.trim()).filter(Boolean)
            : ['General Assistance'];

        const steps = [
            { num: 1, title: '1. Choose Service' },
            { num: 2, title: '2. Service Details' },
            { num: 3, title: '3. Date & Time' },
            { num: 4, title: '4. Location' },
            { num: 5, title: '5. Duration & Helper' },
            { num: 6, title: '6. Review Summary' },
            { num: 7, title: '7. Confirmation' }
        ];

        let stepHtml = '';
        if (w.step === 1) {
            stepHtml = `
                <h5 class="mb-3">Step 1: Choose Public Service Category</h5>
                <div class="row g-3">
                    ${this.services.map(s => `
                        <div class="col-md-6">
                            <div class="p-3 rounded-3 border ${Number(w.serviceCategoryId) === s.id ? 'border-primary bg-primary-subtle' : 'bg-white'}"
                                 style="cursor:pointer"
                                 onclick="QH.wizard.serviceCategoryId = ${s.id}; QH.renderBookingWizard(document.getElementById('dashboardTabContent'))">
                                <div class="d-flex justify-content-between align-items-center mb-1">
                                    <h6 class="mb-0 fw-bold text-navy"><i class="bi ${this.escapeHtml(s.iconName || 'bi-check-circle')} me-2"></i>${this.escapeHtml(s.name)}</h6>
                                    <span class="badge bg-success">₹${s.hourlyRate}/hr</span>
                                </div>
                                <p class="small text-muted mb-1">${this.escapeHtml(s.description)}</p>
                                <small class="text-teal fw-semibold">Tasks: ${this.escapeHtml(s.subServices || '')}</small>
                            </div>
                        </div>
                    `).join('')}
                </div>
            `;
        } else if (w.step === 2) {
            stepHtml = `
                <h5 class="mb-3">Step 2: Enter Service Details (${this.escapeHtml(selectedCategory?.name)})</h5>
                ${selectedCategory?.safetyNotice ? `<div class="qh-safety-alert small mb-3"><i class="bi bi-shield-exclamation me-1"></i>${this.escapeHtml(selectedCategory.safetyNotice)}</div>` : ''}
                <div class="mb-3">
                    <label class="form-label">Specific Assistance Task *</label>
                    <select id="wizSubService" class="form-select">
                        ${subServicesList.map(task => `<option value="${this.escapeHtml(task)}" ${w.subService === task ? 'selected' : ''}>${this.escapeHtml(task)}</option>`).join('')}
                    </select>
                </div>
                <div class="mb-3">
                    <label class="form-label">Describe How the Assistant Can Help You *</label>
                    <textarea id="wizDescription" class="form-control" rows="3" placeholder="e.g., Need help filling out Senior Citizen Pension form and reading document checklist...">${this.escapeHtml(w.serviceDescription)}</textarea>
                </div>
                <div class="mb-2">
                    <label class="form-label">Special Instructions / Accessibility Needs (Optional)</label>
                    <input type="text" id="wizInstructions" class="form-control" value="${this.escapeHtml(w.instructions)}" placeholder="e.g., Please walk slowly; meet me near Gate 1 bench">
                </div>
            `;
        } else if (w.step === 3) {
            stepHtml = `
                <h5 class="mb-3">Step 3: Select Preferred Date & Time</h5>
                <div class="row g-3">
                    <div class="col-md-6">
                        <label class="form-label">Booking Date *</label>
                        <input type="date" id="wizDate" class="form-control" value="${this.escapeHtml(w.bookingDate)}" min="${new Date().toISOString().split('T')[0]}">
                    </div>
                    <div class="col-md-6">
                        <label class="form-label">Preferred Start Time *</label>
                        <input type="time" id="wizTime" class="form-control" value="${this.escapeHtml(w.bookingTime)}">
                    </div>
                </div>
                <p class="small text-muted mt-3 mb-0"><i class="bi bi-info-circle me-1"></i>Our scheduling system automatically checks that you do not have overlapping bookings.</p>
            `;
        } else if (w.step === 4) {
            stepHtml = `
                <h5 class="mb-3">Step 4: Enter Public Service Location</h5>
                <div class="mb-3">
                    <label class="form-label">Full Meeting Address / Public Office / Railway Station / Bank Branch *</label>
                    <input type="text" id="wizLocation" class="form-control" value="${this.escapeHtml(w.location)}" placeholder="e.g., State Bank of India, Lajpat Nagar Main Branch, Counter 2, New Delhi">
                </div>
                <div class="p-3 rounded-3 bg-light border small text-muted">
                    <i class="bi bi-geo-alt-fill text-danger me-1"></i>
                    For your safety, always schedule assistance at official public service buildings, railway stations, banks, or facilitation centers during working hours.
                </div>
            `;
        } else if (w.step === 5) {
            stepHtml = `
                <h5 class="mb-3">Step 5: Select Duration & Preferred Assistant</h5>
                <div class="row g-3">
                    <div class="col-md-6">
                        <label class="form-label">Estimated Duration (Hours) *</label>
                        <select id="wizDuration" class="form-select" onchange="QH.captureCurrentWizardFields(); QH.renderBookingWizard(document.getElementById('dashboardTabContent'))">
                            ${[1, 2, 3, 4, 5, 6].map(hr => `
                                <option value="${hr}" ${Number(w.durationHours) === hr ? 'selected' : ''}>
                                    ${hr} Hour${hr > 1 ? 's' : ''} — ₹${hr * hourlyRate} (at ₹${hourlyRate}/hr)
                                </option>
                            `).join('')}
                        </select>
                    </div>
                    <div class="col-md-6">
                        <label class="form-label">Select Approved Assistant (Or Leave Open)</label>
                        <select id="wizAssistant" class="form-select">
                            <option value="">Any Available Approved Assistant (Fastest Match)</option>
                            ${this.approvedAssistants.map(a => `
                                <option value="${a.userId}" ${String(w.preferredAssistantId) === String(a.userId) ? 'selected' : ''}>
                                    ${this.escapeHtml(a.fullName)} (★ ${a.averageRating || '5.0'} • ${this.escapeHtml(a.languages)})
                                </option>
                            `).join('')}
                        </select>
                    </div>
                </div>
                <div class="p-3 rounded-3 bg-primary-subtle border border-primary mt-3 d-flex justify-content-between align-items-center">
                    <div>
                        <div class="fw-bold text-navy">Estimated Service Charge Calculation</div>
                        <div class="small text-muted">${w.durationHours} Hour(s) × ₹${hourlyRate}/hour standard rate</div>
                    </div>
                    <div class="fs-3 fw-bold text-primary">₹${estimatedTotal}.00</div>
                </div>
            `;
        } else if (w.step === 6) {
            const chosenAssistant = this.approvedAssistants.find(a => String(a.userId) === String(w.preferredAssistantId));
            stepHtml = `
                <h5 class="mb-3">Step 6: Review Your Booking Summary</h5>
                <div class="p-3 rounded-3 bg-light border mb-3">
                    <div class="row g-3">
                        <div class="col-sm-6"><strong>Service Category:</strong><br>${this.escapeHtml(selectedCategory?.name)}</div>
                        <div class="col-sm-6"><strong>Specific Task:</strong><br>${this.escapeHtml(w.subService)}</div>
                        <div class="col-sm-6"><strong>Date & Time:</strong><br>${this.escapeHtml(w.bookingDate)} at ${this.escapeHtml(w.bookingTime)}</div>
                        <div class="col-sm-6"><strong>Duration & Rate:</strong><br>${w.durationHours} hour(s) × ₹${hourlyRate}/hr = <strong class="text-success">₹${estimatedTotal}.00</strong></div>
                        <div class="col-sm-6"><strong>Location:</strong><br>${this.escapeHtml(w.location)}</div>
                        <div class="col-sm-6"><strong>Preferred Assistant:</strong><br>${chosenAssistant ? this.escapeHtml(chosenAssistant.fullName) : 'Open to First Approved Assistant'}</div>
                        <div class="col-12"><strong>Service Description:</strong><br>${this.escapeHtml(w.serviceDescription)}</div>
                    </div>
                </div>
                <div class="qh-safety-alert small">
                    <i class="bi bi-shield-lock-fill me-1"></i>
                    <strong>Reminder:</strong> Payment (₹${estimatedTotal}) is tracked transparently and payable after service completion. Never share ATM PINs, OTPs, or passwords.
                </div>
            `;
        } else if (w.step === 7 && w.createdBooking) {
            const b = w.createdBooking;
            stepHtml = `
                <div class="text-center py-4">
                    <div class="qh-service-icon teal mx-auto mb-3" style="width:72px;height:72px;font-size:2.2rem;">
                        <i class="bi bi-check-lg"></i>
                    </div>
                    <h3 class="text-navy">Booking Confirmed! (${this.escapeHtml(b.bookingCode)})</h3>
                    <p class="text-muted mx-auto" style="max-width:540px;">
                        Your assistance request for <strong>${this.escapeHtml(b.serviceCategoryName)}</strong> on <strong>${b.bookingDate}</strong> at <strong>${b.bookingTime}</strong> has been saved and notified to verified assistants.
                    </p>
                    <div class="p-3 rounded-3 bg-light border d-inline-block text-start mb-4" style="min-width:320px;">
                        <div><strong>Booking Code:</strong> ${this.escapeHtml(b.bookingCode)}</div>
                        <div><strong>Status:</strong> <span class="qh-badge badge-${b.status}">${b.status}</span></div>
                        <div><strong>Estimated Charge:</strong> ₹${b.totalAmount} (${b.durationHours} hr × ₹${b.hourlyRate}/hr)</div>
                        <div><strong>Payment Ref:</strong> ${this.escapeHtml(b.transactionReference || 'Pending')}</div>
                    </div>
                    <div class="d-flex justify-content-center gap-3">
                        <button class="btn-qh-primary" onclick="QH.openBookingDetailsModal(${b.id})">
                            <i class="bi bi-eye"></i> View Booking Details
                        </button>
                        <button class="btn-qh-outline" onclick="QH.wizard.step = 1; QH.wizard.createdBooking = null; QH.switchTab('bookings')">
                            Go to My Bookings
                        </button>
                    </div>
                </div>
            `;
        }

        container.innerHTML = `
            <div class="qh-card">
                <div class="d-flex justify-content-between align-items-center mb-3">
                    <h4 class="mb-0"><i class="bi bi-calendar2-plus text-blue me-2"></i>Book Public Service Assistance</h4>
                    <span class="badge bg-teal text-white px-3 py-2">Standard Rate: ₹${hourlyRate}/Hour</span>
                </div>

                <!-- 7-Step Progress Indicator -->
                <div class="qh-wizard-steps">
                    ${steps.map(s => `
                        <div class="qh-wizard-step ${w.step === s.num ? 'active' : (w.step > s.num ? 'completed' : '')}">
                            ${s.title}
                        </div>
                    `).join('')}
                </div>

                <div class="py-2">${stepHtml}</div>

                ${w.step < 7 ? `
                    <div class="d-flex justify-content-between pt-4 mt-3 border-top">
                        <button class="btn-qh-outline" ${w.step === 1 ? 'disabled' : ''} onclick="QH.wizardPrevStep()">
                            <i class="bi bi-arrow-left"></i> Previous Step
                        </button>
                        ${w.step < 6 ? `
                            <button class="btn-qh-primary" onclick="QH.wizardNextStep()">
                                Next Step <i class="bi bi-arrow-right"></i>
                            </button>
                        ` : `
                            <button class="btn-qh-teal btn-lg" id="confirmBookingBtn" onclick="QH.submitBookingWizard()">
                                <i class="bi bi-check2-circle"></i> Confirm Booking (₹${estimatedTotal})
                            </button>
                        `}
                    </div>
                ` : ''}
            </div>
        `;
    },

    wizardPrevStep() {
        this.captureCurrentWizardFields();
        if (this.wizard.step > 1) {
            this.wizard.step--;
            this.renderBookingWizard(document.getElementById('dashboardTabContent'));
        }
    },

    wizardNextStep() {
        this.captureCurrentWizardFields();
        const w = this.wizard;
        if (w.step === 2 && (!w.serviceDescription || w.serviceDescription.trim().length < 5)) {
            this.toast('Please enter a short description of how the assistant can help you.', 'warning');
            return;
        }
        if (w.step === 3 && (!w.bookingDate || !w.bookingTime)) {
            this.toast('Please select both a valid booking date and start time.', 'warning');
            return;
        }
        if (w.step === 4 && (!w.location || w.location.trim().length < 4)) {
            this.toast('Please enter the meeting location or public service office address.', 'warning');
            return;
        }
        if (w.step < 6) {
            w.step++;
            this.renderBookingWizard(document.getElementById('dashboardTabContent'));
        }
    },

    captureCurrentWizardFields() {
        const w = this.wizard;
        const sub = document.getElementById('wizSubService');
        if (sub) w.subService = sub.value;
        const desc = document.getElementById('wizDescription');
        if (desc) w.serviceDescription = desc.value.trim();
        const inst = document.getElementById('wizInstructions');
        if (inst) w.instructions = inst.value.trim();
        const dt = document.getElementById('wizDate');
        if (dt) w.bookingDate = dt.value;
        const tm = document.getElementById('wizTime');
        if (tm) w.bookingTime = tm.value;
        const loc = document.getElementById('wizLocation');
        if (loc) w.location = loc.value.trim();
        const dur = document.getElementById('wizDuration');
        if (dur) w.durationHours = parseInt(dur.value, 10);
        const asst = document.getElementById('wizAssistant');
        if (asst) w.preferredAssistantId = asst.value || '';
    },

    async submitBookingWizard() {
        const btn = document.getElementById('confirmBookingBtn');
        if (btn) {
            btn.disabled = true;
            btn.innerHTML = `<span class="spinner-border spinner-border-sm me-2"></span>Submitting Booking...`;
        }
        try {
            const w = this.wizard;
            const payload = {
                serviceCategoryId: Number(w.serviceCategoryId),
                preferredAssistantId: w.preferredAssistantId ? Number(w.preferredAssistantId) : null,
                subService: w.subService,
                serviceDescription: w.serviceDescription,
                bookingDate: w.bookingDate,
                bookingTime: w.bookingTime,
                durationHours: Number(w.durationHours),
                location: w.location,
                instructions: w.instructions,
                paymentMethod: w.paymentMethod
            };
            const created = await this.api('/api/bookings', {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            this.wizard.createdBooking = created;
            this.wizard.step = 7;
            await this.refreshNotificationsBadge();
            this.toast(`Booking ${created.bookingCode} created successfully!`, 'success');
            this.renderBookingWizard(document.getElementById('dashboardTabContent'));
        } catch (err) {
            this.toast(err.message, 'error');
            if (btn) {
                btn.disabled = false;
                btn.innerHTML = `<i class="bi bi-check2-circle"></i> Confirm Booking`;
            }
        }
    },

    renderCitizenBookingsTab(container) {
        const statuses = ['ALL', 'PENDING', 'ACCEPTED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'];
        const filtered = this.bookingFilter === 'ALL'
            ? this.citizenBookings
            : this.citizenBookings.filter(b => b.status === this.bookingFilter);

        container.innerHTML = `
            <div class="qh-card">
                <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
                    <h4 class="mb-0"><i class="bi bi-journal-bookmark text-blue me-2"></i>My Assistance Bookings</h4>
                    <button class="btn-qh-primary btn-sm" onclick="QH.wizard.step = 1; QH.switchTab('book')">
                        <i class="bi bi-plus-lg"></i> New Booking
                    </button>
                </div>
                <div class="d-flex flex-wrap gap-2 mb-4">
                    ${statuses.map(st => `
                        <button class="btn btn-sm ${this.bookingFilter === st ? 'btn-primary' : 'btn-outline-secondary'} rounded-pill px-3 fw-semibold"
                                onclick="QH.bookingFilter = '${st}'; QH.renderCitizenBookingsTab(document.getElementById('dashboardTabContent'))">
                            ${st.replace('_', ' ')}
                        </button>
                    `).join('')}
                </div>
                ${this.renderBookingCardsList(filtered, 'CITIZEN')}
            </div>
        `;
    },

    renderBookingCardsList(bookings, viewerRole) {
        if (!bookings || bookings.length === 0) {
            return `
                <div class="text-center py-5 border rounded-3 bg-light">
                    <i class="bi bi-calendar-x fs-1 text-muted"></i>
                    <p class="text-muted mt-2 mb-0">No bookings found in this category.</p>
                </div>
            `;
        }
        return `
            <div class="row g-3">
                ${bookings.map(b => `
                    <div class="col-md-6">
                        <div class="p-3 rounded-3 border bg-white h-100 d-flex flex-column justify-content-between shadow-sm">
                            <div>
                                <div class="d-flex justify-content-between align-items-center mb-2">
                                    <span class="fw-bold text-navy">${this.escapeHtml(b.bookingCode)}</span>
                                    <span class="qh-badge badge-${b.status}">${b.status.replace('_', ' ')}</span>
                                </div>
                                <h5 class="mb-1">${this.escapeHtml(b.serviceCategoryName)}</h5>
                                <div class="small text-teal fw-semibold mb-2">${this.escapeHtml(b.subService || '')}</div>
                                <p class="small text-muted mb-2">${this.escapeHtml(b.serviceDescription)}</p>
                                <div class="small text-dark d-flex flex-column gap-1 mb-3">
                                    <div><i class="bi bi-calendar-event text-primary me-2"></i><strong>Date & Time:</strong> ${b.bookingDate} at ${b.bookingTime} (${b.durationHours} hr)</div>
                                    <div><i class="bi bi-geo-alt text-danger me-2"></i><strong>Location:</strong> ${this.escapeHtml(b.location)}</div>
                                    ${viewerRole === 'CITIZEN' ? `
                                        <div><i class="bi bi-person-badge text-teal me-2"></i><strong>Assistant:</strong> ${b.assistantName ? `${this.escapeHtml(b.assistantName)} (${this.escapeHtml(b.assistantPhone || '')})` : 'Awaiting Assistant Acceptance'}</div>
                                    ` : `
                                        <div><i class="bi bi-person-heart text-primary me-2"></i><strong>Citizen:</strong> ${this.escapeHtml(b.citizenName)} (${this.escapeHtml(b.citizenPhone || '')})</div>
                                    `}
                                    <div><i class="bi bi-currency-rupee text-success me-2"></i><strong>Total Charge:</strong> ₹${b.totalAmount} (₹${b.hourlyRate}/hr) • Payment: <span class="fw-bold">${b.paymentStatus || 'PENDING'}</span></div>
                                </div>
                            </div>
                            <div class="d-flex flex-wrap gap-2 pt-2 border-top">
                                <button class="btn-qh-outline btn-sm py-1 px-3" onclick="QH.openBookingDetailsModal(${b.id})">
                                    <i class="bi bi-eye"></i> View Details
                                </button>
                                ${viewerRole === 'CITIZEN' && (b.status === 'PENDING' || b.status === 'ACCEPTED') ? `
                                    <button class="btn btn-sm btn-outline-danger fw-semibold" onclick="QH.cancelBookingAction(${b.id})">
                                        <i class="bi bi-x-circle"></i> Cancel
                                    </button>
                                ` : ''}
                                ${viewerRole === 'CITIZEN' && b.status === 'COMPLETED' && !b.hasReview ? `
                                    <button class="btn-qh-teal btn-sm py-1 px-3" onclick="QH.openBookingDetailsModal(${b.id})">
                                        <i class="bi bi-star-fill"></i> Rate & Review
                                    </button>
                                ` : ''}
                                ${viewerRole === 'ASSISTANT' && b.status === 'PENDING' ? `
                                    <button class="btn btn-sm btn-success fw-semibold" onclick="QH.assistantBookingAction(${b.id}, 'accept')">
                                        <i class="bi bi-check-lg"></i> Accept
                                    </button>
                                    <button class="btn btn-sm btn-outline-danger fw-semibold" onclick="QH.assistantBookingAction(${b.id}, 'reject')">
                                        <i class="bi bi-x-lg"></i> Reject
                                    </button>
                                ` : ''}
                                ${viewerRole === 'ASSISTANT' && b.status === 'ACCEPTED' ? `
                                    <button class="btn btn-sm btn-primary fw-semibold" onclick="QH.assistantBookingAction(${b.id}, 'start')">
                                        <i class="bi bi-play-fill"></i> Start Service
                                    </button>
                                ` : ''}
                                ${viewerRole === 'ASSISTANT' && b.status === 'IN_PROGRESS' ? `
                                    <button class="btn btn-sm btn-success fw-semibold" onclick="QH.assistantBookingAction(${b.id}, 'complete')">
                                        <i class="bi bi-check2-circle"></i> Complete Service
                                    </button>
                                ` : ''}
                            </div>
                        </div>
                    </div>
                `).join('')}
            </div>
        `;
    },

    // =========================================================================
    // BOOKING DETAILS MODAL WITH 4-STAGE PROGRESS TIMELINE & REVIEW FORM
    // =========================================================================
    async openBookingDetailsModal(bookingId) {
        try {
            const b = await this.api(`/api/bookings/${bookingId}`);
            const body = document.getElementById('bookingDetailsModalBody');

            const isAccepted = ['ACCEPTED', 'IN_PROGRESS', 'COMPLETED'].includes(b.status);
            const isStarted = ['IN_PROGRESS', 'COMPLETED'].includes(b.status);
            const isCompleted = b.status === 'COMPLETED';

            body.innerHTML = `
                <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 pb-3 border-bottom">
                    <div>
                        <span class="text-muted small">Booking Reference</span>
                        <h4 class="mb-0">${this.escapeHtml(b.bookingCode)} — ${this.escapeHtml(b.serviceCategoryName)}</h4>
                    </div>
                    <span class="qh-badge badge-${b.status} fs-6">${b.status.replace('_', ' ')}</span>
                </div>

                <!-- 4-Stage Booking Progress Timeline -->
                <div class="qh-timeline">
                    <div class="qh-timeline-step done">
                        <div class="fw-bold"><i class="bi bi-1-circle-fill me-1"></i>Booking Created</div>
                        <small class="d-block">${b.createdAt ? b.createdAt.replace('T', ' ').substring(0, 16) : 'Submitted'}</small>
                    </div>
                    <div class="qh-timeline-step ${isAccepted ? 'done' : (b.status === 'PENDING' ? 'current' : '')}">
                        <div class="fw-bold"><i class="bi bi-2-circle-fill me-1"></i>Assistant Accepted</div>
                        <small class="d-block">${b.acceptedAt ? b.acceptedAt.replace('T', ' ').substring(0, 16) : (b.status === 'REJECTED' ? 'Declined' : 'Pending')}</small>
                    </div>
                    <div class="qh-timeline-step ${isStarted ? 'done' : (b.status === 'ACCEPTED' ? 'current' : '')}">
                        <div class="fw-bold"><i class="bi bi-3-circle-fill me-1"></i>Service Started</div>
                        <small class="d-block">${b.startedAt ? b.startedAt.replace('T', ' ').substring(0, 16) : 'Scheduled'}</small>
                    </div>
                    <div class="qh-timeline-step ${isCompleted ? 'done' : (b.status === 'IN_PROGRESS' ? 'current' : '')}">
                        <div class="fw-bold"><i class="bi bi-4-circle-fill me-1"></i>Service Completed</div>
                        <small class="d-block">${b.completedAt ? b.completedAt.replace('T', ' ').substring(0, 16) : 'Awaiting'}</small>
                    </div>
                </div>

                <div class="row g-3 mb-3">
                    <div class="col-md-6">
                        <div class="p-3 rounded-3 bg-light border h-100">
                            <h6 class="fw-bold text-navy">Citizen Information</h6>
                            <div><strong>Name:</strong> ${this.escapeHtml(b.citizenName)}</div>
                            <div><strong>Phone:</strong> ${this.escapeHtml(b.citizenPhone || 'N/A')}</div>
                            <div><strong>Email:</strong> ${this.escapeHtml(b.citizenEmail || 'N/A')}</div>
                            ${b.citizenAccessibilityNotes ? `<div class="mt-1 small text-teal"><strong>Accessibility Notes:</strong> ${this.escapeHtml(b.citizenAccessibilityNotes)}</div>` : ''}
                        </div>
                    </div>
                    <div class="col-md-6">
                        <div class="p-3 rounded-3 bg-light border h-100">
                            <h6 class="fw-bold text-navy">Assigned Assistant</h6>
                            ${b.assistantName ? `
                                <div><strong>Name:</strong> ${this.escapeHtml(b.assistantName)} (★ ${b.assistantRating || '5.0'})</div>
                                <div><strong>Phone:</strong> ${this.escapeHtml(b.assistantPhone || 'N/A')}</div>
                                <div><strong>Email:</strong> ${this.escapeHtml(b.assistantEmail || 'N/A')}</div>
                            ` : `<div class="text-muted">Awaiting acceptance by an approved assistant.</div>`}
                        </div>
                    </div>
                </div>

                <div class="p-3 rounded-3 bg-white border mb-3">
                    <div class="row g-2">
                        <div class="col-sm-6"><strong>Specific Task:</strong> ${this.escapeHtml(b.subService || b.serviceCategoryName)}</div>
                        <div class="col-sm-6"><strong>Date & Time:</strong> ${b.bookingDate} at ${b.bookingTime}</div>
                        <div class="col-sm-6"><strong>Duration & Rate:</strong> ${b.durationHours} hr(s) × ₹${b.hourlyRate}/hr</div>
                        <div class="col-sm-6"><strong>Total Amount:</strong> <span class="fw-bold text-success">₹${b.totalAmount}</span> (${b.paymentStatus || 'PENDING'} • ${this.escapeHtml(b.transactionReference || '')})</div>
                        <div class="col-12"><strong>Location:</strong> ${this.escapeHtml(b.location)}</div>
                        <div class="col-12"><strong>Description:</strong> ${this.escapeHtml(b.serviceDescription)}</div>
                        ${b.instructions ? `<div class="col-12"><strong>Special Instructions:</strong> ${this.escapeHtml(b.instructions)}</div>` : ''}
                        ${b.cancellationReason ? `<div class="col-12 text-danger"><strong>Cancellation Reason:</strong> ${this.escapeHtml(b.cancellationReason)}</div>` : ''}
                        ${b.rejectionReason ? `<div class="col-12 text-danger"><strong>Decline Reason:</strong> ${this.escapeHtml(b.rejectionReason)}</div>` : ''}
                    </div>
                </div>

                <!-- Review Submission Section for Citizen on Completed Booking -->
                ${this.user && this.user.role === 'CITIZEN' && b.status === 'COMPLETED' && !b.hasReview ? `
                    <div class="p-3 rounded-3 bg-primary-subtle border border-primary mb-3">
                        <h6 class="fw-bold text-navy mb-2"><i class="bi bi-star-fill text-warning me-1"></i>Rate & Review This Completed Service</h6>
                        <form onsubmit="QH.submitModalReview(event, ${b.id})">
                            <div class="row g-2">
                                <div class="col-md-4">
                                    <label class="form-label small">Rating (1 to 5 Stars)</label>
                                    <select id="modalReviewRating" class="form-select" required>
                                        <option value="5">★★★★★ (5 - Excellent)</option>
                                        <option value="4">★★★★☆ (4 - Very Good)</option>
                                        <option value="3">★★★☆☆ (3 - Satisfactory)</option>
                                        <option value="2">★★☆☆☆ (2 - Poor / Issue)</option>
                                        <option value="1">★☆☆☆☆ (1 - Unacceptable)</option>
                                    </select>
                                </div>
                                <div class="col-md-8">
                                    <label class="form-label small">Your Feedback</label>
                                    <input type="text" id="modalReviewFeedback" class="form-control" required placeholder="Share how the assistant helped you...">
                                </div>
                                <div class="col-12 d-flex justify-content-between align-items-center mt-2">
                                    <div class="form-check">
                                        <input type="checkbox" id="modalReviewComplaint" class="form-check-input">
                                        <label class="form-check-label small text-danger fw-semibold" for="modalReviewComplaint">
                                            Flag this feedback as a formal complaint for Admin review
                                        </label>
                                    </div>
                                    <button type="submit" class="btn-qh-primary btn-sm">Submit Review</button>
                                </div>
                            </div>
                        </form>
                    </div>
                ` : ''}

                ${b.hasReview ? `
                    <div class="p-3 rounded-3 bg-success-subtle border border-success mb-3">
                        <div class="fw-bold text-success">Citizen Review Submitted (${'★'.repeat(b.reviewRating || 5)})</div>
                        <div class="small text-dark">"${this.escapeHtml(b.reviewFeedback)}"</div>
                    </div>
                ` : ''}

                <div class="d-flex justify-content-end gap-2">
                    ${(this.user?.role === 'CITIZEN' || this.user?.role === 'ADMIN') && (b.status === 'PENDING' || b.status === 'ACCEPTED') ? `
                        <button class="btn btn-outline-danger" data-bs-dismiss="modal" onclick="QH.cancelBookingAction(${b.id})">
                            <i class="bi bi-x-circle"></i> Cancel Booking
                        </button>
                    ` : ''}
                    <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">Close</button>
                </div>
            `;

            new bootstrap.Modal(document.getElementById('bookingDetailsModal')).show();
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async submitModalReview(event, bookingId) {
        event.preventDefault();
        try {
            const payload = {
                bookingId: bookingId,
                rating: parseInt(document.getElementById('modalReviewRating').value, 10),
                feedback: document.getElementById('modalReviewFeedback').value.trim(),
                complaint: document.getElementById('modalReviewComplaint').checked
            };
            await this.api('/api/reviews', {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            bootstrap.Modal.getInstance(document.getElementById('bookingDetailsModal'))?.hide();
            this.toast('Thank you! Your review has been recorded.', 'success');
            await this.loadPublicTestimonials();
            await this.switchTab(this.currentTab);
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async cancelBookingAction(bookingId) {
        try {
            await this.api(`/api/bookings/${bookingId}/cancel`, {
                method: 'PUT',
                body: JSON.stringify({ reason: 'Cancelled via user dashboard.' })
            });
            this.toast('Booking has been cancelled.', 'info');
            await this.refreshNotificationsBadge();
            await this.switchTab(this.currentTab);
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async renderCitizenReviewsTab(container) {
        const myReviews = await this.api('/api/reviews/my');
        const unreviewedCompleted = this.citizenBookings.filter(b => b.status === 'COMPLETED' && !b.hasReview);

        container.innerHTML = `
            ${unreviewedCompleted.length > 0 ? `
                <div class="qh-card mb-4 border-primary">
                    <h5 class="mb-3"><i class="bi bi-star text-warning me-2"></i>Completed Bookings Eligible for Review</h5>
                    <div class="row g-3">
                        ${unreviewedCompleted.map(b => `
                            <div class="col-md-6">
                                <div class="p-3 border rounded-3 bg-light d-flex justify-content-between align-items-center">
                                    <div>
                                        <strong>${this.escapeHtml(b.bookingCode)} — ${this.escapeHtml(b.serviceCategoryName)}</strong>
                                        <div class="small text-muted">Assistant: ${this.escapeHtml(b.assistantName)} • Date: ${b.bookingDate}</div>
                                    </div>
                                    <button class="btn-qh-primary btn-sm" onclick="QH.openBookingDetailsModal(${b.id})">
                                        Rate Now
                                    </button>
                                </div>
                            </div>
                        `).join('')}
                    </div>
                </div>
            ` : ''}

            <div class="qh-card">
                <h4 class="mb-3"><i class="bi bi-chat-square-quote text-teal me-2"></i>My Submitted Reviews (${myReviews.length})</h4>
                ${myReviews.length === 0 ? `<p class="text-muted mb-0">You have not submitted any reviews yet.</p>` : `
                    <div class="row g-3">
                        ${myReviews.map(r => `
                            <div class="col-md-6">
                                <div class="p-3 border rounded-3 bg-white">
                                    <div class="d-flex justify-content-between mb-1">
                                        <span class="fw-bold text-navy">${this.escapeHtml(r.bookingCode)} (${this.escapeHtml(r.serviceCategoryName)})</span>
                                        <span class="text-warning fw-bold">${'★'.repeat(r.rating)}</span>
                                    </div>
                                    <p class="small mb-2">"${this.escapeHtml(r.feedback)}"</p>
                                    <div class="small text-muted">Assistant: ${this.escapeHtml(r.assistantName)}</div>
                                    ${r.adminResponse ? `<div class="mt-2 p-2 rounded bg-light small text-navy"><strong>Admin Response:</strong> ${this.escapeHtml(r.adminResponse)}</div>` : ''}
                                </div>
                            </div>
                        `).join('')}
                    </div>
                `}
            </div>
        `;
    },

    renderCitizenHelpTab(container) {
        container.innerHTML = `
            <div class="qh-card">
                <h4 class="mb-3"><i class="bi bi-shield-lock text-teal me-2"></i>Citizen Safety Guide & Support</h4>
                <div class="qh-safety-alert mb-4">
                    <h6 class="fw-bold mb-1"><i class="bi bi-exclamation-triangle-fill me-1"></i>Strict Banking Security Rule</h6>
                    <p class="mb-0 small">
                        Quick Help assistants are trained to help you fill out paper deposit/withdrawal forms, KYC documents, and read receipts.
                        <strong>Never share your ATM PIN, OTP, UPI PIN, NetBanking password, or CVV</strong> with any assistant or stranger.
                    </p>
                </div>
                <div class="row g-3">
                    <div class="col-md-6">
                        <div class="p-3 border rounded-3 bg-light h-100">
                            <h6 class="fw-bold text-navy">Transparent Service Charge (₹60/Hour)</h6>
                            <p class="small text-muted mb-0">1 Hour = ₹60 • 2 Hours = ₹120 • 3 Hours = ₹180. Always check the total amount shown on your booking card before paying.</p>
                        </div>
                    </div>
                    <div class="col-md-6">
                        <div class="p-3 border rounded-3 bg-light h-100">
                            <h6 class="fw-bold text-navy">24×7 Senior Citizen Helpdesk</h6>
                            <p class="small text-muted mb-0">Call Toll-Free: <strong>1800-11-6060</strong> or flag any completed booking review as a Complaint for immediate Admin action.</p>
                        </div>
                    </div>
                </div>
            </div>
        `;
    },

    // =========================================================================
    // ASSISTANT WORKSPACE TABS & ACTIONS
    // =========================================================================
    async renderAssistantTab(tabId, container) {
        this.assistantBookings = await this.api('/api/bookings/assistant');
        const pendingRequests = this.assistantBookings.filter(b => b.status === 'PENDING');
        const activeBookings = this.assistantBookings.filter(b => ['ACCEPTED', 'IN_PROGRESS'].includes(b.status));
        const completedBookings = this.assistantBookings.filter(b => b.status === 'COMPLETED');
        const verStatus = this.user.verificationStatus || 'PENDING';

        const statusBanner = verStatus !== 'APPROVED' ? `
            <div class="alert ${verStatus === 'PENDING' ? 'alert-warning' : 'alert-danger'} d-flex justify-content-between align-items-center mb-4">
                <div>
                    <strong><i class="bi bi-shield-exclamation me-1"></i>Assistant Verification Status: ${verStatus}</strong>
                    <div class="small">${verStatus === 'PENDING'
                        ? 'Your assistant application is awaiting Admin approval. You will be able to accept citizen bookings as soon as an Admin approves your profile.'
                        : `Your application was marked REJECTED (${this.escapeHtml(this.user.adminRemarks || '')}). You can update and re-submit your application anytime.`}</div>
                </div>
                <button class="btn btn-sm btn-dark fw-semibold" onclick="QH.switchTab('application')">Update Application</button>
            </div>
        ` : '';

        if (tabId === 'overview') {
            container.innerHTML = `
                ${statusBanner}
                <div class="row g-3 mb-4">
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Pending Requests</div>
                                <div class="qh-stat-value">${pendingRequests.length}</div>
                            </div>
                            <div class="qh-stat-icon bg-warning-subtle text-warning"><i class="bi bi-inbox-fill"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Active / Accepted</div>
                                <div class="qh-stat-value">${activeBookings.length}</div>
                            </div>
                            <div class="qh-stat-icon bg-primary-subtle text-primary"><i class="bi bi-play-circle-fill"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Completed Services</div>
                                <div class="qh-stat-value">${this.user.totalCompletedServices || completedBookings.length}</div>
                            </div>
                            <div class="qh-stat-icon bg-success-subtle text-success"><i class="bi bi-check2-circle"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Total Earnings</div>
                                <div class="qh-stat-value">₹${this.user.totalEarnings || 0}</div>
                            </div>
                            <div class="qh-stat-icon bg-info-subtle text-teal"><i class="bi bi-cash-coin"></i></div>
                        </div>
                    </div>
                </div>

                <div class="qh-card mb-4">
                    <h5 class="mb-3"><i class="bi bi-bell-fill text-warning me-2"></i>Pending Citizen Booking Requests (${pendingRequests.length})</h5>
                    ${this.renderBookingCardsList(pendingRequests, 'ASSISTANT')}
                </div>

                <div class="qh-card">
                    <h5 class="mb-3"><i class="bi bi-lightning-charge-fill text-blue me-2"></i>Active & Accepted Services (${activeBookings.length})</h5>
                    ${this.renderBookingCardsList(activeBookings, 'ASSISTANT')}
                </div>
            `;
        } else if (tabId === 'requests') {
            container.innerHTML = `
                ${statusBanner}
                <div class="qh-card">
                    <h4 class="mb-3">Incoming Citizen Booking Requests</h4>
                    ${this.renderBookingCardsList(pendingRequests, 'ASSISTANT')}
                </div>
            `;
        } else if (tabId === 'assigned') {
            container.innerHTML = `
                <div class="qh-card">
                    <h4 class="mb-3">My Assigned & Active Bookings</h4>
                    ${this.renderBookingCardsList(activeBookings, 'ASSISTANT')}
                </div>
            `;
        } else if (tabId === 'earnings') {
            container.innerHTML = `
                <div class="qh-card mb-4">
                    <div class="d-flex justify-content-between align-items-center">
                        <div>
                            <h4 class="mb-1">Earnings & Completed Service History</h4>
                            <p class="text-muted small mb-0">Calculated at standard Quick Help rate of ₹60/hour.</p>
                        </div>
                        <div class="text-end">
                            <span class="small text-muted d-block">Total Verified Earnings</span>
                            <span class="fs-2 fw-bold text-success">₹${this.user.totalEarnings || 0}</span>
                        </div>
                    </div>
                </div>
                <div class="qh-card">
                    ${this.renderBookingCardsList(completedBookings, 'ASSISTANT')}
                </div>
            `;
        } else if (tabId === 'application') {
            this.renderAssistantApplicationTab(container);
        }
    },

    async assistantBookingAction(bookingId, action) {
        try {
            await this.api(`/api/bookings/${bookingId}/${action}`, {
                method: 'PUT',
                body: JSON.stringify({ reason: `Action ${action} triggered by assistant.` })
            });
            const labels = {
                accept: 'Booking accepted! Citizen has been notified.',
                reject: 'Booking request declined.',
                start: 'Service session started! Status is now IN_PROGRESS.',
                complete: 'Service marked COMPLETED! Payment & earnings updated.'
            };
            this.toast(labels[action] || 'Booking updated.', 'success');
            this.user = await this.api('/api/auth/profile');
            await this.refreshNotificationsBadge();
            await this.switchTab(this.currentTab);
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    renderAssistantApplicationTab(container) {
        const u = this.user;
        container.innerHTML = `
            <div class="row g-4">
                <div class="col-lg-5">
                    <div class="qh-card">
                        <h5 class="mb-3"><i class="bi bi-patch-check text-teal me-2"></i>Verification & Availability</h5>
                        <div class="p-3 rounded-3 bg-light border mb-3">
                            <div class="small text-muted">Current Admin Verification Status</div>
                            <div class="mt-1"><span class="qh-badge badge-${u.verificationStatus || 'PENDING'}">${u.verificationStatus || 'PENDING'}</span></div>
                            ${u.adminRemarks ? `<div class="small text-muted mt-2"><strong>Remarks:</strong> ${this.escapeHtml(u.adminRemarks)}</div>` : ''}
                        </div>

                        <form onsubmit="QH.updateAssistantAvailability(event)">
                            <div class="form-check form-switch mb-3">
                                <input class="form-check-input" type="checkbox" id="asstAvailableToggle" ${u.available !== false ? 'checked' : ''}>
                                <label class="form-check-label fw-bold text-navy" for="asstAvailableToggle">
                                    Available to Receive New Citizen Bookings
                                </label>
                            </div>
                            <div class="mb-3">
                                <label class="form-label">Working Hours / Schedule</label>
                                <input type="text" id="asstScheduleInput" class="form-control" value="${this.escapeHtml(u.availability || 'Mon-Sat, 9:00 AM - 6:00 PM')}" required>
                            </div>
                            <button type="submit" class="btn-qh-teal w-100">
                                <i class="bi bi-check2-circle"></i> Save Availability Status
                            </button>
                        </form>

                        <hr class="my-4">
                        <h6 class="fw-bold text-navy">Upload Private Verification ID Document</h6>
                        <p class="small text-muted">Accepted formats: PDF, JPG, PNG (Max 5 MB). Stored in private non-public storage.</p>
                        <form onsubmit="QH.uploadVerificationDocument(event)">
                            <div class="input-group">
                                <input type="file" id="asstDocFile" class="form-control" accept=".pdf,.jpg,.jpeg,.png" required>
                                <button type="submit" class="btn btn-outline-primary fw-semibold">Upload</button>
                            </div>
                        </form>
                    </div>
                </div>

                <div class="col-lg-7">
                    <div class="qh-card">
                        <h5 class="mb-3"><i class="bi bi-person-vcard text-blue me-2"></i>Assistant Application & Credentials</h5>
                        <form onsubmit="QH.submitAssistantApplicationForm(event)">
                            <div class="row g-3">
                                <div class="col-md-6">
                                    <label class="form-label">Full Name *</label>
                                    <input type="text" id="appFullName" class="form-control" value="${this.escapeHtml(u.fullName)}" required>
                                </div>
                                <div class="col-md-6">
                                    <label class="form-label">Phone Number *</label>
                                    <input type="text" id="appPhone" class="form-control" value="${this.escapeHtml(u.phone)}" required>
                                </div>
                                <div class="col-12">
                                    <label class="form-label">Service Zone / Address *</label>
                                    <input type="text" id="appAddress" class="form-control" value="${this.escapeHtml(u.address || '')}" required>
                                </div>
                                <div class="col-12">
                                    <label class="form-label">Public Service Skills *</label>
                                    <textarea id="appSkills" class="form-control" rows="2" required>${this.escapeHtml(u.skills || '')}</textarea>
                                </div>
                                <div class="col-12">
                                    <label class="form-label">Prior Experience *</label>
                                    <textarea id="appExperience" class="form-control" rows="2" required>${this.escapeHtml(u.experience || '')}</textarea>
                                </div>
                                <div class="col-md-6">
                                    <label class="form-label">Spoken Languages *</label>
                                    <input type="text" id="appLanguages" class="form-control" value="${this.escapeHtml(u.languages || '')}" required>
                                </div>
                                <div class="col-md-6">
                                    <label class="form-label">Availability Schedule *</label>
                                    <input type="text" id="appAvailability" class="form-control" value="${this.escapeHtml(u.availability || '')}" required>
                                </div>
                                <div class="col-12">
                                    <button type="submit" class="btn-qh-primary">
                                        <i class="bi bi-send-check"></i> Submit / Update Assistant Application
                                    </button>
                                </div>
                            </div>
                        </form>
                    </div>
                </div>
            </div>
        `;
    },

    async updateAssistantAvailability(event) {
        event.preventDefault();
        try {
            const available = document.getElementById('asstAvailableToggle').checked;
            const availability = document.getElementById('asstScheduleInput').value.trim();
            await this.api('/api/assistants/availability', {
                method: 'PUT',
                body: JSON.stringify({ available, availability })
            });
            this.user = await this.api('/api/auth/profile');
            this.toast('Availability updated successfully!', 'success');
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async submitAssistantApplicationForm(event) {
        event.preventDefault();
        try {
            const payload = {
                fullName: document.getElementById('appFullName').value.trim(),
                phone: document.getElementById('appPhone').value.trim(),
                address: document.getElementById('appAddress').value.trim(),
                skills: document.getElementById('appSkills').value.trim(),
                experience: document.getElementById('appExperience').value.trim(),
                languages: document.getElementById('appLanguages').value.trim(),
                availability: document.getElementById('appAvailability').value.trim()
            };
            await this.api('/api/assistants/apply', {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            this.user = await this.api('/api/auth/profile');
            this.toast('Assistant application details saved!', 'success');
            this.renderAssistantApplicationTab(document.getElementById('dashboardTabContent'));
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async uploadVerificationDocument(event) {
        event.preventDefault();
        const fileInput = document.getElementById('asstDocFile');
        if (!fileInput.files.length) return;
        const formData = new FormData();
        formData.append('file', fileInput.files[0]);
        try {
            const res = await this.api('/api/files/upload-document', {
                method: 'POST',
                body: formData
            });
            this.toast(res.message, 'success');
            fileInput.value = '';
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    // =========================================================================
    // ADMIN DASHBOARD & PLATFORM MANAGEMENT TABS
    // =========================================================================
    async renderAdminTab(tabId, container) {
        if (tabId === 'overview') {
            const [stats, assistants, bookings] = await Promise.all([
                this.api('/api/admin/dashboard'),
                this.api('/api/admin/assistants'),
                this.api('/api/admin/bookings')
            ]);
            const pendingApps = assistants.filter(a => a.verificationStatus === 'PENDING');

            const catEntries = Object.entries(stats.bookingsByCategory || {});
            const statusEntries = Object.entries(stats.bookingsByStatus || {});
            const totalBookingsCount = Math.max(stats.totalBookings || 1, 1);

            container.innerHTML = `
                <div class="row g-3 mb-4">
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Total Citizens</div>
                                <div class="qh-stat-value">${stats.totalCitizens}</div>
                            </div>
                            <div class="qh-stat-icon bg-primary-subtle text-primary"><i class="bi bi-people-fill"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Total Assistants (${stats.approvedAssistants} Approved)</div>
                                <div class="qh-stat-value">${stats.totalAssistants}</div>
                            </div>
                            <div class="qh-stat-icon bg-info-subtle text-teal"><i class="bi bi-person-badge-fill"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Pending Applications</div>
                                <div class="qh-stat-value text-warning">${stats.pendingAssistantApplications}</div>
                            </div>
                            <div class="qh-stat-icon bg-warning-subtle text-warning"><i class="bi bi-person-exclamation"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-3">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Total Bookings (${stats.completedBookings} Done)</div>
                                <div class="qh-stat-value">${stats.totalBookings}</div>
                            </div>
                            <div class="qh-stat-icon bg-success-subtle text-success"><i class="bi bi-calendar2-check-fill"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-4">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Pending Bookings</div>
                                <div class="qh-stat-value">${stats.pendingBookings}</div>
                            </div>
                            <div class="qh-stat-icon bg-warning-subtle text-warning"><i class="bi bi-clock-history"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-4">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Completed Service Revenue</div>
                                <div class="qh-stat-value text-success">₹${stats.totalRevenue}</div>
                            </div>
                            <div class="qh-stat-icon bg-success-subtle text-success"><i class="bi bi-currency-rupee"></i></div>
                        </div>
                    </div>
                    <div class="col-sm-6 col-xl-4">
                        <div class="qh-stat-card">
                            <div>
                                <div class="qh-stat-label">Open Citizen Complaints</div>
                                <div class="qh-stat-value ${stats.openComplaints > 0 ? 'text-danger' : ''}">${stats.openComplaints}</div>
                            </div>
                            <div class="qh-stat-icon bg-danger-subtle text-danger"><i class="bi bi-exclamation-octagon-fill"></i></div>
                        </div>
                    </div>
                </div>

                <!-- Charts Row: Service Category & Booking Status Distribution -->
                <div class="row g-4 mb-4">
                    <div class="col-lg-6">
                        <div class="qh-card">
                            <h5 class="mb-3"><i class="bi bi-bar-chart-fill text-blue me-2"></i>Service Category Distribution</h5>
                            <div class="d-flex flex-column gap-3">
                                ${catEntries.map(([name, count]) => {
                                    const pct = Math.round((count / totalBookingsCount) * 100);
                                    return `
                                        <div>
                                            <div class="d-flex justify-content-between small fw-semibold mb-1">
                                                <span>${this.escapeHtml(name)}</span>
                                                <span>${count} booking(s) (${pct}%)</span>
                                            </div>
                                            <div class="progress" style="height: 10px;">
                                                <div class="progress-bar bg-primary" style="width: ${Math.max(pct, 4)}%"></div>
                                            </div>
                                        </div>
                                    `;
                                }).join('')}
                            </div>
                        </div>
                    </div>
                    <div class="col-lg-6">
                        <div class="qh-card">
                            <h5 class="mb-3"><i class="bi bi-pie-chart-fill text-teal me-2"></i>Booking Status Distribution</h5>
                            <div class="d-flex flex-column gap-3">
                                ${statusEntries.map(([st, count]) => {
                                    const pct = Math.round((count / totalBookingsCount) * 100);
                                    return `
                                        <div>
                                            <div class="d-flex justify-content-between small fw-semibold mb-1">
                                                <span><span class="qh-badge badge-${st}">${st}</span></span>
                                                <span>${count} (${pct}%)</span>
                                            </div>
                                            <div class="progress" style="height: 10px;">
                                                <div class="progress-bar bg-teal" style="width: ${Math.max(pct, 4)}%"></div>
                                            </div>
                                        </div>
                                    `;
                                }).join('')}
                            </div>
                        </div>
                    </div>
                </div>

                <!-- Pending Assistant Applications Queue -->
                <div class="qh-card mb-4">
                    <div class="d-flex justify-content-between align-items-center mb-3">
                        <h5 class="mb-0"><i class="bi bi-person-check-fill text-warning me-2"></i>Pending Assistant Applications (${pendingApps.length})</h5>
                        <button class="btn btn-sm btn-outline-primary" onclick="QH.switchTab('assistants')">Manage All Assistants</button>
                    </div>
                    ${pendingApps.length === 0 ? `<p class="text-muted mb-0">All assistant applications have been reviewed.</p>` : `
                        <div class="table-responsive">
                            <table class="table align-middle mb-0">
                                <thead class="table-light">
                                    <tr>
                                        <th>Applicant</th>
                                        <th>Skills & Experience</th>
                                        <th>Languages & Schedule</th>
                                        <th>Status</th>
                                        <th class="text-end">Actions</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    ${pendingApps.map(a => `
                                        <tr>
                                            <td>
                                                <div class="fw-bold text-navy">${this.escapeHtml(a.fullName)}</div>
                                                <div class="small text-muted">${this.escapeHtml(a.email)} • ${this.escapeHtml(a.phone)}</div>
                                            </td>
                                            <td class="small">
                                                <div><strong>Skills:</strong> ${this.escapeHtml(a.skills)}</div>
                                                <div class="text-muted">${this.escapeHtml(a.experience)}</div>
                                            </td>
                                            <td class="small">
                                                <div>${this.escapeHtml(a.languages)}</div>
                                                <div class="text-muted">${this.escapeHtml(a.availability)}</div>
                                            </td>
                                            <td><span class="qh-badge badge-${a.verificationStatus}">${a.verificationStatus}</span></td>
                                            <td class="text-end">
                                                <button class="btn btn-sm btn-success me-1" onclick="QH.adminReviewAssistant(${a.id}, 'approve')">
                                                    <i class="bi bi-check-lg"></i> Approve
                                                </button>
                                                <button class="btn btn-sm btn-outline-danger" onclick="QH.adminReviewAssistant(${a.id}, 'reject')">
                                                    <i class="bi bi-x-lg"></i> Reject
                                                </button>
                                            </td>
                                        </tr>
                                    `).join('')}
                                </tbody>
                            </table>
                        </div>
                    `}
                </div>

                <!-- Recent Bookings Table -->
                <div class="qh-card">
                    <h5 class="mb-3"><i class="bi bi-table text-navy me-2"></i>Recent Platform Bookings</h5>
                    ${this.renderAdminBookingsTable(bookings.slice(0, 6))}
                </div>
            `;
        } else if (tabId === 'assistants') {
            const assistants = await this.api('/api/admin/assistants');
            container.innerHTML = `
                <div class="qh-card">
                    <h4 class="mb-3"><i class="bi bi-person-badge text-teal me-2"></i>Assistant Applications & Verification Management</h4>
                    <div class="table-responsive">
                        <table class="table align-middle">
                            <thead class="table-light">
                                <tr>
                                    <th>Assistant</th>
                                    <th>Skills & Experience</th>
                                    <th>Languages & Availability</th>
                                    <th>Stats</th>
                                    <th>Verification</th>
                                    <th class="text-end">Admin Action</th>
                                </tr>
                            </thead>
                            <tbody>
                                ${assistants.map(a => `
                                    <tr>
                                        <td>
                                            <div class="fw-bold text-navy">${this.escapeHtml(a.fullName)}</div>
                                            <div class="small text-muted">${this.escapeHtml(a.email)}</div>
                                            <div class="small text-muted">${this.escapeHtml(a.phone)}</div>
                                        </td>
                                        <td class="small" style="max-width:260px;">
                                            <div><strong>Skills:</strong> ${this.escapeHtml(a.skills)}</div>
                                            <div class="text-muted">${this.escapeHtml(a.experience)}</div>
                                        </td>
                                        <td class="small">
                                            <div>${this.escapeHtml(a.languages)}</div>
                                            <div class="text-muted">${this.escapeHtml(a.availability)}</div>
                                        </td>
                                        <td class="small">
                                            <div>★ ${a.averageRating || 0}</div>
                                            <div>${a.totalCompletedServices || 0} completed (₹${a.totalEarnings || 0})</div>
                                        </td>
                                        <td><span class="qh-badge badge-${a.verificationStatus}">${a.verificationStatus}</span></td>
                                        <td class="text-end">
                                            ${a.verificationStatus !== 'APPROVED' ? `
                                                <button class="btn btn-sm btn-success me-1" onclick="QH.adminReviewAssistant(${a.id}, 'approve')">Approve</button>
                                            ` : ''}
                                            ${a.verificationStatus !== 'REJECTED' ? `
                                                <button class="btn btn-sm btn-outline-danger" onclick="QH.adminReviewAssistant(${a.id}, 'reject')">Reject</button>
                                            ` : ''}
                                        </td>
                                    </tr>
                                `).join('')}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;
        } else if (tabId === 'citizens') {
            const users = await this.api('/api/admin/users');
            container.innerHTML = `
                <div class="qh-card">
                    <h4 class="mb-3"><i class="bi bi-people text-blue me-2"></i>User Management (Citizens & Assistants)</h4>
                    <div class="table-responsive">
                        <table class="table align-middle">
                            <thead class="table-light">
                                <tr>
                                    <th>ID</th>
                                    <th>Full Name</th>
                                    <th>Email & Phone</th>
                                    <th>Role</th>
                                    <th>Account Status</th>
                                    <th class="text-end">Action</th>
                                </tr>
                            </thead>
                            <tbody>
                                ${users.map(u => `
                                    <tr>
                                        <td>#${u.id}</td>
                                        <td class="fw-bold text-navy">${this.escapeHtml(u.fullName)}</td>
                                        <td class="small">${this.escapeHtml(u.email)}<br><span class="text-muted">${this.escapeHtml(u.phone)}</span></td>
                                        <td><span class="badge bg-secondary">${u.role}</span></td>
                                        <td>
                                            <span class="qh-badge ${u.suspended ? 'badge-SUSPENDED' : 'badge-ACTIVE'}">
                                                ${u.suspended ? 'SUSPENDED' : 'ACTIVE'}
                                            </span>
                                        </td>
                                        <td class="text-end">
                                            ${u.role !== 'ADMIN' ? `
                                                <button class="btn btn-sm ${u.suspended ? 'btn-success' : 'btn-outline-danger'}"
                                                        onclick="QH.adminToggleUserSuspend(${u.id}, ${!u.suspended})">
                                                    ${u.suspended ? 'Reactivate' : 'Suspend'}
                                                </button>
                                            ` : '<span class="text-muted small">Protected</span>'}
                                        </td>
                                    </tr>
                                `).join('')}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;
        } else if (tabId === 'services') {
            const categories = await this.api('/api/admin/services');
            container.innerHTML = `
                <div class="row g-4">
                    <div class="col-lg-5">
                        <div class="qh-card mb-4">
                            <h5 class="mb-3"><i class="bi bi-currency-rupee text-success me-1"></i>Manage Global Service Charge</h5>
                            <form onsubmit="QH.adminUpdateGlobalRate(event)" class="d-flex gap-2">
                                <input type="number" id="adminGlobalRate" class="form-control" value="60" min="10" step="5" required>
                                <button type="submit" class="btn-qh-teal text-nowrap">Update Rate (₹/hr)</button>
                            </form>
                        </div>
                        <div class="qh-card">
                            <h5 class="mb-3"><i class="bi bi-plus-circle text-blue me-1"></i>Add Service Category</h5>
                            <form onsubmit="QH.adminCreateServiceCategory(event)">
                                <div class="mb-2">
                                    <label class="form-label small">Code *</label>
                                    <input type="text" id="catCode" class="form-control" placeholder="e.g., HEALTHCARE_DESK" required>
                                </div>
                                <div class="mb-2">
                                    <label class="form-label small">Category Name *</label>
                                    <input type="text" id="catName" class="form-control" placeholder="e.g., Hospital & OPD Desk Guidance" required>
                                </div>
                                <div class="mb-2">
                                    <label class="form-label small">Hourly Rate (₹) *</label>
                                    <input type="number" id="catRate" class="form-control" value="60" min="10" required>
                                </div>
                                <div class="mb-2">
                                    <label class="form-label small">Description *</label>
                                    <textarea id="catDesc" class="form-control" rows="2" required></textarea>
                                </div>
                                <div class="mb-3">
                                    <label class="form-label small">Covered Sub-Services (Comma separated)</label>
                                    <input type="text" id="catSubs" class="form-control" placeholder="OPD registration, Pharmacy queue help">
                                </div>
                                <button type="submit" class="btn-qh-primary w-100">Create Service Category</button>
                            </form>
                        </div>
                    </div>
                    <div class="col-lg-7">
                        <div class="qh-card">
                            <h5 class="mb-3">Existing Service Categories (${categories.length})</h5>
                            <div class="d-flex flex-column gap-3">
                                ${categories.map(c => `
                                    <div class="p-3 border rounded-3 bg-white">
                                        <div class="d-flex justify-content-between align-items-center">
                                            <h6 class="mb-0 fw-bold text-navy">${this.escapeHtml(c.name)} <small class="text-muted">(${this.escapeHtml(c.code)})</small></h6>
                                            <span class="badge bg-success">₹${c.hourlyRate}/hr</span>
                                        </div>
                                        <p class="small text-muted my-1">${this.escapeHtml(c.description)}</p>
                                        <div class="small text-teal"><strong>Sub-services:</strong> ${this.escapeHtml(c.subServices || '')}</div>
                                    </div>
                                `).join('')}
                            </div>
                        </div>
                    </div>
                </div>
            `;
        } else if (tabId === 'bookings') {
            const bookings = await this.api('/api/admin/bookings');
            container.innerHTML = `
                <div class="qh-card">
                    <h4 class="mb-3"><i class="bi bi-calendar3 text-blue me-2"></i>Platform Bookings Management (${bookings.length})</h4>
                    ${this.renderAdminBookingsTable(bookings)}
                </div>
            `;
        } else if (tabId === 'payments') {
            const payments = await this.api('/api/admin/payments');
            container.innerHTML = `
                <div class="qh-card">
                    <h4 class="mb-3"><i class="bi bi-credit-card text-teal me-2"></i>Service Charge & Payment Tracking</h4>
                    <div class="table-responsive">
                        <table class="table align-middle">
                            <thead class="table-light">
                                <tr>
                                    <th>Transaction Ref</th>
                                    <th>Booking Code</th>
                                    <th>Citizen</th>
                                    <th>Amount</th>
                                    <th>Method</th>
                                    <th>Status</th>
                                    <th>Timestamp</th>
                                </tr>
                            </thead>
                            <tbody>
                                ${payments.map(p => `
                                    <tr>
                                        <td class="fw-bold">${this.escapeHtml(p.transactionReference)}</td>
                                        <td>${this.escapeHtml(p.booking?.bookingCode || '')}</td>
                                        <td>${this.escapeHtml(p.booking?.citizen?.fullName || '')}</td>
                                        <td class="fw-bold text-success">₹${p.amount}</td>
                                        <td>${this.escapeHtml(p.paymentMethod)}</td>
                                        <td><span class="qh-badge badge-${p.status}">${p.status}</span></td>
                                        <td class="small text-muted">${p.paymentTimestamp ? p.paymentTimestamp.replace('T', ' ').substring(0, 16) : ''}</td>
                                    </tr>
                                `).join('')}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;
        } else if (tabId === 'reviews') {
            const reviews = await this.api('/api/admin/reviews');
            container.innerHTML = `
                <div class="qh-card">
                    <h4 class="mb-3"><i class="bi bi-chat-left-quote text-blue me-2"></i>Citizen Reviews & Complaints Resolution</h4>
                    <div class="table-responsive">
                        <table class="table align-middle">
                            <thead class="table-light">
                                <tr>
                                    <th>Booking</th>
                                    <th>Citizen & Assistant</th>
                                    <th>Rating & Feedback</th>
                                    <th>Complaint Status</th>
                                    <th class="text-end">Action</th>
                                </tr>
                            </thead>
                            <tbody>
                                ${reviews.map(r => `
                                    <tr>
                                        <td class="fw-bold">${this.escapeHtml(r.bookingCode)}<br><small class="text-muted">${this.escapeHtml(r.serviceCategoryName)}</small></td>
                                        <td class="small">
                                            <div><strong>Citizen:</strong> ${this.escapeHtml(r.citizenName)}</div>
                                            <div><strong>Assistant:</strong> ${this.escapeHtml(r.assistantName)}</div>
                                        </td>
                                        <td class="small" style="max-width:300px;">
                                            <div class="text-warning fw-bold">${'★'.repeat(r.rating)}</div>
                                            <div>"${this.escapeHtml(r.feedback)}"</div>
                                            ${r.adminResponse ? `<div class="text-teal mt-1"><strong>Admin:</strong> ${this.escapeHtml(r.adminResponse)}</div>` : ''}
                                        </td>
                                        <td>
                                            <span class="badge ${r.complaint ? (r.complaintStatus === 'RESOLVED' ? 'bg-success' : 'bg-danger') : 'bg-secondary'}">
                                                ${r.complaint ? `COMPLAINT: ${r.complaintStatus}` : 'STANDARD REVIEW'}
                                            </span>
                                        </td>
                                        <td class="text-end">
                                            ${r.complaint && r.complaintStatus !== 'RESOLVED' ? `
                                                <button class="btn btn-sm btn-primary" onclick="QH.adminResolveComplaint(${r.id})">Resolve Complaint</button>
                                            ` : '<span class="text-muted small">Checked</span>'}
                                        </td>
                                    </tr>
                                `).join('')}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;
        } else if (tabId === 'logs') {
            const logs = await this.api('/api/admin/activity-logs');
            container.innerHTML = `
                <div class="qh-card">
                    <h4 class="mb-3"><i class="bi bi-shield-check text-navy me-2"></i>Platform Security & Activity Logs</h4>
                    <div class="table-responsive">
                        <table class="table table-sm align-middle">
                            <thead class="table-light">
                                <tr>
                                    <th>Timestamp</th>
                                    <th>Actor</th>
                                    <th>Role</th>
                                    <th>Action</th>
                                    <th>Details</th>
                                </tr>
                            </thead>
                            <tbody>
                                ${logs.map(l => `
                                    <tr>
                                        <td class="small text-muted text-nowrap">${l.createdAt ? l.createdAt.replace('T', ' ').substring(0, 19) : ''}</td>
                                        <td class="small fw-semibold">${this.escapeHtml(l.actorEmail)}</td>
                                        <td><span class="badge bg-light text-dark border">${this.escapeHtml(l.actorRole)}</span></td>
                                        <td><code class="text-navy fw-bold">${this.escapeHtml(l.action)}</code></td>
                                        <td class="small">${this.escapeHtml(l.details)}</td>
                                    </tr>
                                `).join('')}
                            </tbody>
                        </table>
                    </div>
                </div>
            `;
        }
    },

    renderAdminBookingsTable(bookings) {
        if (!bookings || bookings.length === 0) {
            return `<p class="text-muted mb-0">No bookings recorded yet.</p>`;
        }
        return `
            <div class="table-responsive">
                <table class="table align-middle mb-0">
                    <thead class="table-light">
                        <tr>
                            <th>Code</th>
                            <th>Service</th>
                            <th>Citizen</th>
                            <th>Assistant</th>
                            <th>Date & Slot</th>
                            <th>Charge</th>
                            <th>Status</th>
                            <th class="text-end">Actions</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${bookings.map(b => `
                            <tr>
                                <td class="fw-bold text-navy">${this.escapeHtml(b.bookingCode)}</td>
                                <td>${this.escapeHtml(b.serviceCategoryName)}</td>
                                <td class="small">${this.escapeHtml(b.citizenName)}</td>
                                <td class="small">${this.escapeHtml(b.assistantName || 'Unassigned')}</td>
                                <td class="small">${b.bookingDate} ${b.bookingTime} (${b.durationHours}h)</td>
                                <td class="fw-bold">₹${b.totalAmount}</td>
                                <td><span class="qh-badge badge-${b.status}">${b.status}</span></td>
                                <td class="text-end">
                                    <button class="btn btn-sm btn-outline-primary me-1" onclick="QH.openBookingDetailsModal(${b.id})">Details</button>
                                    ${(b.status === 'PENDING' || b.status === 'ACCEPTED') ? `
                                        <button class="btn btn-sm btn-outline-danger" onclick="QH.cancelBookingAction(${b.id})">Cancel</button>
                                    ` : ''}
                                </td>
                            </tr>
                        `).join('')}
                    </tbody>
                </table>
            </div>
        `;
    },

    async adminReviewAssistant(profileId, decision) {
        try {
            await this.api(`/api/admin/assistants/${profileId}/${decision}`, {
                method: 'PUT',
                body: JSON.stringify({ remarks: `Application ${decision}d by Administrator.` })
            });
            this.toast(`Assistant application ${decision}d successfully!`, 'success');
            await this.loadApprovedAssistants();
            await this.switchTab(this.currentTab);
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async adminToggleUserSuspend(userId, suspend) {
        try {
            await this.api(`/api/admin/users/${userId}/suspend`, {
                method: 'PUT',
                body: JSON.stringify({ suspended: suspend })
            });
            this.toast(`User account ${suspend ? 'suspended' : 'reactivated'} successfully.`, 'info');
            await this.switchTab('citizens');
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async adminUpdateGlobalRate(event) {
        event.preventDefault();
        try {
            const rate = document.getElementById('adminGlobalRate').value;
            const res = await this.api('/api/admin/services/hourly-rate', {
                method: 'PUT',
                body: JSON.stringify({ hourlyRate: rate })
            });
            this.toast(res.message, 'success');
            await this.loadPublicServices();
            await this.switchTab('services');
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async adminCreateServiceCategory(event) {
        event.preventDefault();
        try {
            const payload = {
                code: document.getElementById('catCode').value.trim(),
                name: document.getElementById('catName').value.trim(),
                hourlyRate: parseFloat(document.getElementById('catRate').value),
                description: document.getElementById('catDesc').value.trim(),
                subServices: document.getElementById('catSubs').value.trim(),
                iconName: 'bi-check2-square',
                active: true
            };
            await this.api('/api/admin/services', {
                method: 'POST',
                body: JSON.stringify(payload)
            });
            this.toast('New service category added!', 'success');
            await this.loadPublicServices();
            await this.switchTab('services');
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async adminResolveComplaint(reviewId) {
        try {
            await this.api(`/api/admin/complaints/${reviewId}/resolve`, {
                method: 'PUT',
                body: JSON.stringify({ adminResponse: 'Investigated and resolved by Quick Help Civic Admin.' })
            });
            this.toast('Complaint marked as RESOLVED.', 'success');
            await this.switchTab('reviews');
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    // =========================================================================
    // NOTIFICATIONS & PROFILE TABS (SHARED ACROSS ROLES)
    // =========================================================================
    async renderNotificationsTab(container) {
        await this.refreshNotificationsBadge();
        container.innerHTML = `
            <div class="qh-card">
                <div class="d-flex justify-content-between align-items-center mb-3">
                    <h4 class="mb-0"><i class="bi bi-bell-fill text-blue me-2"></i>Notification Center (${this.unreadCount} Unread)</h4>
                    ${this.unreadCount > 0 ? `
                        <button class="btn-qh-outline btn-sm" onclick="QH.markAllNotificationsRead()">
                            <i class="bi bi-check2-all"></i> Mark All as Read
                        </button>
                    ` : ''}
                </div>
                ${this.notifications.length === 0 ? `<p class="text-muted mb-0">You have no notifications yet.</p>` : `
                    <div class="d-flex flex-column gap-2">
                        ${this.notifications.map(n => `
                            <div class="p-3 rounded-3 border ${n.read ? 'bg-white' : 'bg-primary-subtle border-primary'} d-flex justify-content-between align-items-center gap-3">
                                <div>
                                    <div class="d-flex align-items-center gap-2">
                                        ${!n.read ? `<span class="badge bg-primary">NEW</span>` : ''}
                                        <strong class="text-navy">${this.escapeHtml(n.title)}</strong>
                                        <small class="text-muted">${n.createdAt ? n.createdAt.replace('T', ' ').substring(0, 16) : ''}</small>
                                    </div>
                                    <div class="small text-dark mt-1">${this.escapeHtml(n.message)}</div>
                                </div>
                                <div class="d-flex gap-2">
                                    ${n.relatedBookingId ? `
                                        <button class="btn btn-sm btn-outline-primary text-nowrap" onclick="QH.openBookingDetailsModal(${n.relatedBookingId})">
                                            View Booking
                                        </button>
                                    ` : ''}
                                    ${!n.read ? `
                                        <button class="btn btn-sm btn-light border text-nowrap" onclick="QH.markNotificationRead(${n.id})">
                                            Mark Read
                                        </button>
                                    ` : ''}
                                </div>
                            </div>
                        `).join('')}
                    </div>
                `}
            </div>
        `;
    },

    async markNotificationRead(id) {
        try {
            await this.api(`/api/notifications/${id}/read`, { method: 'PUT' });
            await this.renderNotificationsTab(document.getElementById('dashboardTabContent'));
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async markAllNotificationsRead() {
        try {
            await this.api('/api/notifications/read-all', { method: 'PUT' });
            this.toast('All notifications marked as read.', 'success');
            await this.renderNotificationsTab(document.getElementById('dashboardTabContent'));
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    renderProfileTab(container) {
        const u = this.user;
        container.innerHTML = `
            <div class="row g-4">
                <div class="col-lg-7">
                    <div class="qh-card">
                        <h4 class="mb-3"><i class="bi bi-person-circle text-blue me-2"></i>Edit Personal Profile</h4>
                        <form onsubmit="QH.handleProfileUpdate(event)">
                            <div class="row g-3">
                                <div class="col-md-6">
                                    <label class="form-label">Full Name *</label>
                                    <input type="text" id="profFullName" class="form-control" value="${this.escapeHtml(u.fullName)}" required>
                                </div>
                                <div class="col-md-6">
                                    <label class="form-label">Email Address (Read-only)</label>
                                    <input type="email" class="form-control bg-light" value="${this.escapeHtml(u.email)}" readonly>
                                </div>
                                <div class="col-md-6">
                                    <label class="form-label">Phone Number *</label>
                                    <input type="text" id="profPhone" class="form-control" value="${this.escapeHtml(u.phone)}" required>
                                </div>
                                <div class="col-md-6">
                                    <label class="form-label">Account Role</label>
                                    <input type="text" class="form-control bg-light" value="${this.escapeHtml(u.role)}" readonly>
                                </div>
                                <div class="col-12">
                                    <label class="form-label">Address</label>
                                    <input type="text" id="profAddress" class="form-control" value="${this.escapeHtml(u.address || '')}">
                                </div>
                                ${u.role === 'CITIZEN' ? `
                                    <div class="col-md-4">
                                        <label class="form-label">Age</label>
                                        <input type="number" id="profAge" class="form-control" value="${u.age || ''}">
                                    </div>
                                    <div class="col-md-8">
                                        <label class="form-label">Preferred Language</label>
                                        <input type="text" id="profLang" class="form-control" value="${this.escapeHtml(u.preferredLanguage || '')}">
                                    </div>
                                    <div class="col-12">
                                        <label class="form-label">Accessibility Notes</label>
                                        <input type="text" id="profAccess" class="form-control" value="${this.escapeHtml(u.accessibilityNotes || '')}">
                                    </div>
                                ` : ''}
                                <div class="col-12">
                                    <button type="submit" class="btn-qh-primary">
                                        <i class="bi bi-save"></i> Save Profile Changes
                                    </button>
                                </div>
                            </div>
                        </form>
                    </div>
                </div>

                <div class="col-lg-5">
                    <div class="qh-card mb-4">
                        <h5 class="mb-3"><i class="bi bi-camera text-teal me-2"></i>Profile Photo</h5>
                        <form onsubmit="QH.handlePhotoUpload(event)">
                            <div class="input-group">
                                <input type="file" id="profPhotoFile" class="form-control" accept=".jpg,.jpeg,.png,.webp" required>
                                <button type="submit" class="btn btn-outline-primary fw-semibold">Upload Photo</button>
                            </div>
                            <small class="text-muted d-block mt-1">Validated image upload (JPG/PNG/WEBP, max 5MB).</small>
                        </form>
                    </div>

                    <div class="qh-card">
                        <h5 class="mb-3"><i class="bi bi-key-fill text-warning me-2"></i>Change Password</h5>
                        <form onsubmit="QH.handleChangePassword(event)">
                            <div class="mb-3">
                                <label class="form-label">Current Password *</label>
                                <input type="password" id="pwdCurrent" class="form-control" required>
                            </div>
                            <div class="mb-3">
                                <label class="form-label">New Password (Min 6 chars) *</label>
                                <input type="password" id="pwdNew" class="form-control" required minlength="6">
                            </div>
                            <button type="submit" class="btn-qh-navy w-100">Update Password</button>
                        </form>
                    </div>
                </div>
            </div>
        `;
    },

    async handleProfileUpdate(event) {
        event.preventDefault();
        try {
            const payload = {
                fullName: document.getElementById('profFullName').value.trim(),
                phone: document.getElementById('profPhone').value.trim(),
                address: document.getElementById('profAddress').value.trim(),
                age: document.getElementById('profAge')?.value ? parseInt(document.getElementById('profAge').value, 10) : null,
                preferredLanguage: document.getElementById('profLang')?.value?.trim(),
                accessibilityNotes: document.getElementById('profAccess')?.value?.trim()
            };
            const updated = await this.api('/api/auth/profile', {
                method: 'PUT',
                body: JSON.stringify(payload)
            });
            this.user = updated;
            localStorage.setItem('qh_user', JSON.stringify(updated));
            this.renderSidebar();
            this.toast('Profile updated successfully!', 'success');
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async handlePhotoUpload(event) {
        event.preventDefault();
        const fileInput = document.getElementById('profPhotoFile');
        if (!fileInput.files.length) return;
        const formData = new FormData();
        formData.append('file', fileInput.files[0]);
        try {
            const res = await this.api('/api/files/upload-photo', {
                method: 'POST',
                body: formData
            });
            this.toast(res.message, 'success');
            fileInput.value = '';
        } catch (err) {
            this.toast(err.message, 'error');
        }
    },

    async handleChangePassword(event) {
        event.preventDefault();
        try {
            const payload = {
                currentPassword: document.getElementById('pwdCurrent').value,
                newPassword: document.getElementById('pwdNew').value
            };
            const res = await this.api('/api/auth/change-password', {
                method: 'PUT',
                body: JSON.stringify(payload)
            });
            this.toast(res.message, 'success');
            event.target.reset();
        } catch (err) {
            this.toast(err.message, 'error');
        }
    }
};

document.addEventListener('DOMContentLoaded', () => QH.init());
