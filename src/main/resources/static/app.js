(function () {
    'use strict';

    const normalizedPath = window.location.pathname.replace(/\/+$/, '');
    const isMobileRoute = normalizedPath === '/m' || normalizedPath === '/mobile';
    document.documentElement.classList.toggle('mobile-route', isMobileRoute);
    document.body.classList.toggle('mobile-route', isMobileRoute);

    const nowLocal = (days, hours) => {
        const date = new Date();
        date.setDate(date.getDate() + days);
        date.setHours(date.getHours() + hours);
        date.setMinutes(0, 0, 0);
        const offset = date.getTimezoneOffset() * 60000;
        return new Date(date.getTime() - offset).toISOString().slice(0, 16);
    };

    new Vue({
        el: '#app',
        data() {
            return {
                token: localStorage.getItem('pr_token') || '',
                currentUser: null,
                active: 'overview',
                busy: false,
                pendingRequests: 0,
                message: '',
                error: '',
                notificationsOpen: false,
                loginForm: { username: '', password: '' },
                courseForm: { code: '', name: '', term: '2026 秋季', teacherId: '' },
                memberForm: { studentId: '', groupName: '', groupLeader: false },
                assignmentForm: {
                    courseId: '',
                    title: '',
                    description: '',
                    publishAt: nowLocal(0, 0),
                    submitDueAt: nowLocal(7, 0),
                    reviewDueAt: nowLocal(14, 0),
                    reviewCount: 2,
                    teacherWeight: 70,
                    reviewWeight: 30,
                    anonymous: true,
                    rubricText: '{"内容完整性":30,"规范性":20,"技术质量":30,"表达清晰度":20}'
                },
                submissionForm: { content: '' },
                reviewForm: { scores: {}, comment: '' },
                reviewRubric: {},
                gradeInputs: {},
                aiSuggestions: [],
                aiSuggestion: null,
                aiBusyStudentId: null,
                userForm: { username: '', displayName: '', password: '', role: 'STUDENT' },
                courses: [],
                assignments: [],
                submissions: [],
                reviewTasks: [],
                studentGrades: [],
                workbench: [],
                dashboard: null,
                insight: null,
                selectedInsightAssignmentId: null,
                credibility: null,
                selectedCredibilityAssignmentId: null,
                feedback: null,
                notifications: [],
                unreadCount: 0,
                members: [],
                selectedCourse: null,
                selectedAssignment: null,
                activeReview: null,
                users: [],
                teachers: [],
                students: [],
                auditLogs: []
            };
        },
        computed: {
            userInitial() {
                return this.currentUser?.displayName?.slice(0, 1) || '用';
            },
            greeting() {
                const hour = new Date().getHours();
                if (hour < 6) return '夜深了';
                if (hour < 12) return '上午好';
                if (hour < 18) return '下午好';
                return '晚上好';
            },
            todayLabel() {
                return new Date().toLocaleDateString('zh-CN', {
                    year: 'numeric', month: 'long', day: 'numeric', weekday: 'long'
                });
            },
            roleDescription() {
                return {
                    TEACHER: '今天可以从作业进度、互评质量和评分风险三个方面掌握课程情况。',
                    STUDENT: '查看当前待办，完成作业提交和匿名互评，及时了解课程反馈。',
                    ADMIN: '维护账号、课程与审计记录，保证平台数据和权限状态正常。'
                }[this.currentUser?.role] || '';
            },
            isLoading() {
                return this.pendingRequests > 0;
            },
            roleLabel() {
                return { ADMIN: '管理员', TEACHER: '教师', STUDENT: '学生' }[this.currentUser?.role] || '';
            },
            navItems() {
                const role = this.currentUser?.role;
                const items = [
                    { key: 'overview', label: '工作台', icon: '⌂' },
                    { key: 'courses', label: '课程与分组', icon: '▦' },
                    { key: 'assignments', label: '作业发布', icon: '▤' }
                ];
                if (role === 'STUDENT') {
                    items.push({ key: 'submissions', label: '作业提交', icon: '↥' });
                    items.push({ key: 'reviews', label: '匿名互评', icon: '◇' });
                    items.push({ key: 'grades', label: '我的成绩', icon: '◎' });
                } else if (role === 'TEACHER') {
                    items.push({ key: 'submissions', label: '提交管理', icon: '↥' });
                    items.push({ key: 'grades', label: '终评发布', icon: '◎' });
                    items.push({ key: 'credibility', label: '可信互评', icon: '◉' });
                    items.push({ key: 'insights', label: '质量洞察', icon: '✦' });
                    items.push({ key: 'reports', label: '过程数据', icon: '▥' });
                } else if (role === 'ADMIN') {
                    items.push({ key: 'reports', label: '数据看板', icon: '▥' });
                    items.push({ key: 'users', label: '账号管理', icon: '♙' });
                    items.push({ key: 'audit', label: '审计日志', icon: '◷' });
                }
                return items;
            },
            pendingReviewCount() {
                return this.reviewTasks.filter(item => item.status !== 'COMPLETED').length;
            },
            gradingAssignmentCount() {
                return this.assignments.filter(item => ['REVIEWING', 'GRADING'].includes(item.status)).length;
            },
            radarRings() {
                const levels = [0.25, 0.5, 0.75, 1];
                return levels.map(level => ({
                    key: level,
                    points: this.radarPointString(level)
                }));
            },
            radarAxes() {
                if (!this.insight?.rubricDimensions?.length) return [];
                const centerX = 210;
                const centerY = 145;
                const radius = 104;
                const count = this.insight.rubricDimensions.length;
                return this.insight.rubricDimensions.map((item, index) => {
                    const angle = -Math.PI / 2 + (Math.PI * 2 * index) / count;
                    const ratio = item.maximum ? Math.max(0, Math.min(1, Number(item.average) / Number(item.maximum))) : 0;
                    const x = centerX + Math.cos(angle) * radius;
                    const y = centerY + Math.sin(angle) * radius;
                    const pointX = centerX + Math.cos(angle) * radius * ratio;
                    const pointY = centerY + Math.sin(angle) * radius * ratio;
                    const labelX = centerX + Math.cos(angle) * (radius + 27);
                    const labelY = centerY + Math.sin(angle) * (radius + 27);
                    return {
                        name: item.name,
                        x: x.toFixed(1),
                        y: y.toFixed(1),
                        pointX: pointX.toFixed(1),
                        pointY: pointY.toFixed(1),
                        labelX: labelX.toFixed(1),
                        labelY: labelY.toFixed(1),
                        anchor: Math.abs(labelX - centerX) < 8 ? 'middle' : (labelX > centerX ? 'start' : 'end')
                    };
                });
            },
            radarPolygon() {
                if (!this.insight?.rubricDimensions?.length) return '';
                return this.radarAxes.map(axis => `${axis.pointX},${axis.pointY}`).join(' ');
            },
            credibilityNodes() {
                if (!this.credibility?.reviewEdges?.length) return [];
                const users = new Map();
                this.credibility.reviewEdges.forEach(edge => {
                    if (!users.has(edge.reviewerId)) {
                        users.set(edge.reviewerId, { id: edge.reviewerId, name: edge.reviewerName });
                    }
                    if (!users.has(edge.authorId)) {
                        users.set(edge.authorId, { id: edge.authorId, name: edge.authorName });
                    }
                });
                const list = Array.from(users.values());
                const centerX = 300;
                const centerY = 200;
                const radius = 142;
                return list.map((user, index) => {
                    const angle = -Math.PI / 2 + (Math.PI * 2 * index) / list.length;
                    const number = user.name.match(/\d+$/);
                    return {
                        ...user,
                        x: centerX + Math.cos(angle) * radius,
                        y: centerY + Math.sin(angle) * radius,
                        label: number ? number[0] : user.name.slice(-2)
                    };
                });
            },
            credibilityEdges() {
                if (!this.credibility?.reviewEdges?.length || !this.credibilityNodes.length) return [];
                const nodes = new Map(this.credibilityNodes.map(node => [node.id, node]));
                return this.credibility.reviewEdges.map((edge, index) => {
                    const reviewer = nodes.get(edge.reviewerId);
                    const author = nodes.get(edge.authorId);
                    return {
                        ...edge,
                        index,
                        x1: reviewer.x,
                        y1: reviewer.y,
                        x2: author.x,
                        y2: author.y
                    };
                });
            },
            averageConfidence() {
                if (!this.credibility?.confidenceGrades?.length) return 0;
                const sum = this.credibility.confidenceGrades.reduce((total, item) => total + item.confidencePercent, 0);
                return Math.round(sum / this.credibility.confidenceGrades.length);
            },
            aiSuggestionsByStudent() {
                return this.aiSuggestions.reduce((result, item) => {
                    result[item.studentId] = item;
                    return result;
                }, {});
            }
        },
        async mounted() {
            if (this.token) {
                try {
                    this.currentUser = await this.request('/api/auth/me');
                    await this.refreshAll();
                } catch (error) {
                    this.clearSession();
                }
            }
        },
        methods: {
            fillLogin(username, password) {
                this.loginForm = { username, password };
            },
            async login() {
                this.busy = true;
                this.clearNotice();
                try {
                    const response = await this.request('/api/auth/login', {
                        method: 'POST',
                        body: this.loginForm,
                        auth: false
                    });
                    this.token = response.token;
                    this.currentUser = response.user;
                    localStorage.setItem('pr_token', this.token);
                    await this.refreshAll();
                } catch (error) {
                    this.showError(error.message);
                } finally {
                    this.busy = false;
                }
            },
            async logout() {
                try {
                    await this.request('/api/auth/logout', { method: 'POST' });
                } catch (ignored) {
                    // The local session is cleared even if the server token already expired.
                }
                this.clearSession();
            },
            clearSession() {
                this.token = '';
                this.currentUser = null;
                localStorage.removeItem('pr_token');
            },
            async request(path, options = {}) {
                this.pendingRequests += 1;
                const method = options.method || 'GET';
                const headers = {};
                if (options.auth !== false && this.token) {
                    headers.Authorization = 'Bearer ' + this.token;
                }
                let body = options.body;
                if (body !== undefined && !(body instanceof FormData)) {
                    headers['Content-Type'] = 'application/json';
                    body = JSON.stringify(body);
                }
                try {
                    const response = await fetch(path, { method, headers, body });
                    if (response.status === 401 && options.auth !== false) {
                        this.clearSession();
                    }
                    const contentType = response.headers.get('content-type') || '';
                    const payload = contentType.includes('json')
                        ? await response.json()
                        : await response.text();
                    if (!response.ok) {
                        const message = payload?.message
                            || (payload?.fields && Object.values(payload.fields).join('；'))
                            || payload
                            || '请求失败';
                        throw new Error(message);
                    }
                    return payload;
                } finally {
                    this.pendingRequests = Math.max(0, this.pendingRequests - 1);
                }
            },
            async refreshAll() {
                this.clearNotice();
                await Promise.all([
                    this.loadCourses(),
                    this.loadAssignments(),
                    this.loadNotifications()
                ]);
                if (this.currentUser.role === 'ADMIN') {
                    await Promise.all([this.loadUsers(), this.loadTeachers(), this.loadStudents()]);
                } else if (this.currentUser.role === 'TEACHER') {
                    await this.loadStudents();
                } else {
                    await Promise.all([this.loadReviewTasks(), this.loadStudentGrades()]);
                }
            },
            async navigate(key) {
                this.active = key;
                if (isMobileRoute) {
                    window.scrollTo({ top: 0, behavior: 'auto' });
                }
                this.clearNotice();
                try {
                    if (key === 'courses' && this.currentUser.role === 'ADMIN') {
                        await Promise.all([this.loadTeachers(), this.loadStudents()]);
                    }
                    if (key === 'reviews') await this.loadReviewTasks();
                    if (key === 'grades' && this.currentUser.role === 'STUDENT') await this.loadStudentGrades();
                    if (key === 'users') await this.loadUsers();
                    if (key === 'audit') await this.loadAudit();
                    if (key === 'reports' && this.currentUser.role === 'TEACHER') await this.loadDashboard();
                    if (key === 'insights' && this.currentUser.role === 'TEACHER') await this.loadInsights();
                    if (key === 'credibility' && this.currentUser.role === 'TEACHER') await this.loadCredibility();
                    if (key === 'submissions') await this.loadSubmissions();
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadCourses() {
                this.courses = await this.request('/api/courses');
                if (!this.selectedCourse && this.courses.length) {
                    this.selectedCourse = this.courses[0];
                    this.courseForm.teacherId = this.selectedCourse.teacherId;
                    await this.loadMembers();
                }
            },
            async loadAssignments() {
                this.assignments = await this.request('/api/assignments');
                if (!this.selectedAssignment && this.assignments.length) {
                    this.selectedAssignment = this.assignments[0];
                }
                if (!this.selectedInsightAssignmentId && this.assignments.length) {
                    const preferredInsight = this.assignments.find(item => item.status === 'GRADING')
                        || this.assignments.find(item => item.status === 'REVIEWING')
                        || this.assignments[0];
                    this.selectedInsightAssignmentId = preferredInsight.id;
                }
                if (!this.selectedCredibilityAssignmentId && this.assignments.length) {
                    const preferredCredibility = this.assignments.find(item => item.status === 'GRADING')
                        || this.assignments.find(item => item.status === 'REVIEWING')
                        || this.assignments[0];
                    this.selectedCredibilityAssignmentId = preferredCredibility.id;
                }
            },
            async loadNotifications() {
                this.notifications = await this.request('/api/notifications');
                const count = await this.request('/api/notifications/unread-count');
                this.unreadCount = count.count;
            },
            async loadTeachers() {
                if (this.currentUser.role === 'ADMIN') {
                    this.teachers = await this.request('/api/directory/teachers');
                }
            },
            async loadStudents() {
                if (['ADMIN', 'TEACHER'].includes(this.currentUser.role)) {
                    this.students = await this.request('/api/directory/students');
                }
            },
            async loadMembers() {
                if (!this.selectedCourse) return;
                this.members = await this.request('/api/courses/' + this.selectedCourse.id + '/members');
            },
            async selectCourse(course) {
                this.selectedCourse = course;
                await this.loadMembers();
            },
            async createCourse() {
                try {
                    await this.request('/api/courses', { method: 'POST', body: this.courseForm });
                    this.courseForm = { code: '', name: '', term: '2026 秋季', teacherId: '' };
                    await this.loadCourses();
                    this.showSuccess('课程已创建');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async addMember() {
                if (!this.selectedCourse) return;
                try {
                    await this.request('/api/courses/' + this.selectedCourse.id + '/members', {
                        method: 'POST', body: this.memberForm
                    });
                    this.memberForm = { studentId: '', groupName: '', groupLeader: false };
                    await Promise.all([this.loadMembers(), this.loadCourses()]);
                    this.showSuccess('学生已加入课程');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async createAssignment() {
                try {
                    let rubric;
                    try {
                        rubric = JSON.parse(this.assignmentForm.rubricText);
                    } catch (error) {
                        throw new Error('评分量表必须是合法 JSON');
                    }
                    const payload = {
                        ...this.assignmentForm,
                        rubric,
                        publishAt: this.assignmentForm.publishAt + ':00',
                        submitDueAt: this.assignmentForm.submitDueAt + ':00',
                        reviewDueAt: this.assignmentForm.reviewDueAt + ':00'
                    };
                    delete payload.rubricText;
                    await this.request('/api/courses/' + payload.courseId + '/assignments', {
                        method: 'POST', body: payload
                    });
                    await this.loadAssignments();
                    this.showSuccess('作业草稿已保存');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async publishAssignment(item) {
                try {
                    const updated = await this.request('/api/assignments/' + item.id + '/publish', { method: 'POST' });
                    Object.assign(item, updated);
                    this.selectedAssignment = item;
                    this.showSuccess('作业已发布');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async selectAssignment(item) {
                this.selectedAssignment = item;
                this.selectedInsightAssignmentId = item.id;
                this.selectedCredibilityAssignmentId = item.id;
                this.insight = null;
                this.credibility = null;
                this.aiSuggestion = null;
                this.aiSuggestions = [];
                await this.loadSubmissions();
            },
            async loadSubmissions() {
                if (this.currentUser.role === 'STUDENT') {
                    this.submissions = await this.request('/api/submissions/my');
                } else if (this.selectedAssignment) {
                    this.submissions = await this.request('/api/assignments/' + this.selectedAssignment.id + '/submissions');
                } else {
                    this.submissions = [];
                }
            },
            async submitAssignment() {
                if (!this.selectedAssignment) {
                    this.showError('请先选择作业');
                    return;
                }
                const fileInput = this.$refs.submissionFile;
                const data = new FormData();
                data.append('content', this.submissionForm.content || '');
                if (fileInput && fileInput.files[0]) {
                    data.append('file', fileInput.files[0]);
                }
                try {
                    await this.request('/api/assignments/' + this.selectedAssignment.id + '/submissions', {
                        method: 'POST', body: data
                    });
                    this.submissionForm.content = '';
                    if (fileInput) fileInput.value = '';
                    await this.loadSubmissions();
                    this.showSuccess('作业提交成功');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async generateTasks() {
                if (!this.selectedAssignment) {
                    this.showError('请先选择作业');
                    return;
                }
                if (!window.confirm('生成后互评任务将不可无痕删除，确认继续？')) return;
                try {
                    const result = await this.request('/api/assignments/' + this.selectedAssignment.id + '/review-tasks', {
                        method: 'POST'
                    });
                    this.selectedAssignment.status = 'REVIEWING';
                    this.showSuccess('已生成 ' + result.generated + ' 个互评任务');
                    await this.loadAssignments();
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadReviewTasks() {
                if (this.currentUser.role !== 'STUDENT') return;
                this.reviewTasks = await this.request('/api/review-tasks/my');
            },
            openReview(task) {
                this.activeReview = task;
                const assignment = this.assignments.find(item => item.id === task.assignmentId);
                this.reviewRubric = assignment ? assignment.rubric : {};
                const scores = {};
                Object.keys(this.reviewRubric).forEach(key => {
                    scores[key] = task.scores && task.scores[key] != null ? task.scores[key] : 0;
                });
                this.reviewForm = { scores, comment: task.comment || '' };
            },
            async submitReview(draft) {
                if (!this.activeReview) return;
                try {
                    const response = await this.request(
                        '/api/review-tasks/' + this.activeReview.id + (draft ? '/draft' : '/submit'),
                        { method: draft ? 'PUT' : 'POST', body: this.reviewForm }
                    );
                    Object.assign(this.activeReview, response);
                    await this.loadReviewTasks();
                    this.showSuccess(draft ? '互评草稿已保存' : '互评已提交');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async downloadSubmission(id) {
                await this.download('/api/submissions/' + id + '/file', 'submission-file');
            },
            async downloadReviewFile(id) {
                await this.download('/api/review-tasks/' + id + '/file', 'anonymous-submission');
            },
            async exportCsv() {
                if (!this.selectedAssignment) return;
                await this.download('/api/assignments/' + this.selectedAssignment.id + '/export.csv',
                    'grades-' + this.selectedAssignment.id + '.csv');
            },
            async download(path, filename) {
                try {
                    const response = await fetch(path, { headers: { Authorization: 'Bearer ' + this.token } });
                    if (!response.ok) throw new Error('文件下载失败');
                    const blob = await response.blob();
                    const url = URL.createObjectURL(blob);
                    const link = document.createElement('a');
                    link.href = url;
                    link.download = filename;
                    document.body.appendChild(link);
                    link.click();
                    link.remove();
                    URL.revokeObjectURL(url);
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadWorkbench() {
                if (!this.selectedAssignment) {
                    this.showError('请先选择作业');
                    return;
                }
                try {
                    this.workbench = await this.request('/api/assignments/' + this.selectedAssignment.id + '/grade-workbench');
                    const inputs = {};
                    this.workbench.forEach(item => {
                        inputs[item.studentId] = {
                            teacherScore: item.teacherScore == null ? 70 : item.teacherScore,
                            comment: item.comment || ''
                        };
                    });
                    this.gradeInputs = inputs;
                    await this.loadAiSuggestions();
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadAiSuggestions() {
                if (!this.selectedAssignment) return;
                this.aiSuggestions = await this.request(
                    '/api/assignments/' + this.selectedAssignment.id + '/ai-grading'
                );
            },
            async generateAiSuggestion(item) {
                if (!this.selectedAssignment || this.aiBusyStudentId) return;
                this.aiBusyStudentId = item.studentId;
                try {
                    this.aiSuggestion = await this.request(
                        '/api/assignments/' + this.selectedAssignment.id + '/ai-grading/' + item.studentId,
                        { method: 'POST' }
                    );
                    await this.loadAiSuggestions();
                    this.showSuccess('AI评分建议已生成，请核对证据后采用');
                } catch (error) {
                    this.showError(error.message);
                } finally {
                    this.aiBusyStudentId = null;
                }
            },
            async acceptAiSuggestion() {
                if (!this.aiSuggestion) return;
                try {
                    this.aiSuggestion = await this.request(
                        '/api/ai-grading/' + this.aiSuggestion.id + '/accept',
                        { method: 'POST' }
                    );
                    const input = this.gradeInputs[this.aiSuggestion.studentId];
                    input.teacherScore = Number(this.aiSuggestion.suggestedTeacherScore);
                    const notes = [
                        this.aiSuggestion.summary,
                        this.aiSuggestion.strengths.length
                            ? '建议保留的优点：' + this.aiSuggestion.strengths.join('；')
                            : '',
                        this.aiSuggestion.concerns.length
                            ? '建议复核的问题：' + this.aiSuggestion.concerns.join('；')
                            : ''
                    ].filter(Boolean).join('\n');
                    input.comment = notes.slice(0, 1000);
                    await this.loadAiSuggestions();
                    this.showSuccess('建议已填入评分栏，请教师复核并单独保存');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            closeAiSuggestion() {
                this.aiSuggestion = null;
            },
            async saveGrade(item) {
                try {
                    const input = this.gradeInputs[item.studentId];
                    const updated = await this.request('/api/assignments/' + this.selectedAssignment.id + '/grades', {
                        method: 'POST',
                        body: {
                            studentId: item.studentId,
                            teacherScore: input.teacherScore,
                            comment: input.comment || '教师复核通过'
                        }
                    });
                    Object.assign(item, updated);
                    this.showSuccess('终评已保存');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async publishGrades() {
                if (!this.selectedAssignment) return;
                if (!window.confirm('成绩发布后将生成只读快照，确认继续？')) return;
                try {
                    const result = await this.request('/api/assignments/' + this.selectedAssignment.id + '/publish-grades', {
                        method: 'POST'
                    });
                    this.showSuccess('已发布 ' + result.published + ' 条成绩');
                    await this.loadAssignments();
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadStudentGrades() {
                if (this.currentUser.role === 'STUDENT') {
                    this.studentGrades = await this.request('/api/grades/my');
                }
            },
            async loadFeedback(grade) {
                try {
                    this.feedback = await this.request('/api/grades/' + grade.assignmentId + '/feedback');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadDashboard() {
                if (this.currentUser.role !== 'TEACHER') return;
                if (!this.selectedAssignment) {
                    this.showError('请先选择作业');
                    return;
                }
                try {
                    this.dashboard = await this.request('/api/assignments/' + this.selectedAssignment.id + '/dashboard');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadInsights() {
                if (this.currentUser.role !== 'TEACHER') return;
                if (!this.selectedInsightAssignmentId && this.selectedAssignment) {
                    this.selectedInsightAssignmentId = this.selectedAssignment.id;
                }
                if (!this.selectedInsightAssignmentId) {
                    this.showError('请先选择要分析的作业');
                    return;
                }
                try {
                    this.insight = await this.request('/api/assignments/' + this.selectedInsightAssignmentId + '/insights');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async selectInsightAssignment() {
                const item = this.assignments.find(assignment => assignment.id === this.selectedInsightAssignmentId);
                if (item) this.selectedAssignment = item;
                await this.loadInsights();
            },
            async loadCredibility() {
                if (this.currentUser.role !== 'TEACHER') return;
                if (!this.selectedCredibilityAssignmentId && this.selectedAssignment) {
                    this.selectedCredibilityAssignmentId = this.selectedAssignment.id;
                }
                if (!this.selectedCredibilityAssignmentId && this.assignments.length) {
                    this.selectedCredibilityAssignmentId = this.assignments[0].id;
                }
                if (!this.selectedCredibilityAssignmentId) {
                    this.showError('请先选择要分析的作业');
                    return;
                }
                try {
                    this.credibility = await this.request(
                        '/api/assignments/' + this.selectedCredibilityAssignmentId + '/credibility'
                    );
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async selectCredibilityAssignment() {
                const item = this.assignments.find(assignment => assignment.id === this.selectedCredibilityAssignmentId);
                if (item) this.selectedAssignment = item;
                await this.loadCredibility();
            },
            exportCredibility() {
                if (!this.credibility) return;
                const lines = [
                    '师生共评作业管理平台 - 互评可信度报告',
                    '作业：' + (this.selectedAssignment ? this.selectedAssignment.title : ''),
                    '生成时间：' + this.formatDate(this.credibility.calculatedAt),
                    '',
                    '公平性指数：' + this.credibility.fairnessIndex,
                    '整体一致率：' + this.credibility.agreementRate,
                    '双向互评关系：' + this.credibility.reciprocalPairCount,
                    '可疑评审人：' + this.credibility.suspiciousReviewerCount,
                    '',
                    '评审人可信度：'
                ];
                this.credibility.reviewers.forEach(item => lines.push(
                    '- ' + item.reviewerName + '：' + item.reliabilityScore + ' 分，' + item.biasLabel
                ));
                lines.push('', '学生互评分置信区间：');
                this.credibility.confidenceGrades.forEach(item => lines.push(
                    '- ' + item.studentName + '：' + item.average + '（' + item.lowerBound + '—' + item.upperBound + '）'
                ));
                this.downloadText(lines.join('\n'), 'credibility-' + this.selectedCredibilityAssignmentId + '.txt');
            },
            confidenceStyle(item) {
                return {
                    left: Number(item.lowerBound) + '%',
                    width: Math.max(2, Number(item.upperBound) - Number(item.lowerBound)) + '%'
                };
            },
            reliabilityClass(level) {
                return {
                    '可信': 'reliable',
                    '需关注': 'attention',
                    '高风险': 'unreliable'
                }[level] || 'attention';
            },
            downloadText(content, filename) {
                const blob = new Blob(['\uFEFF' + content], { type: 'text/plain;charset=utf-8' });
                const url = URL.createObjectURL(blob);
                const link = document.createElement('a');
                link.href = url;
                link.download = filename;
                document.body.appendChild(link);
                link.click();
                link.remove();
                URL.revokeObjectURL(url);
                this.showSuccess('分析报告已导出');
            },
            exportInsights() {
                if (!this.insight) return;
                const lines = [
                    '师生共评作业管理平台 - 质量分析摘要',
                    '作业：' + (this.selectedAssignment ? this.selectedAssignment.title : ''),
                    '分析时间：' + this.formatDate(this.insight.calculatedAt),
                    '',
                    '班级互评均分：' + this.insight.classPeerAverage,
                    '高风险学生：' + this.insight.highRiskCount,
                    '中风险学生：' + this.insight.mediumRiskCount,
                    '评语质量提示：' + this.insight.reviewQualityIssues,
                    '相似提交组：' + this.insight.similarPairCount,
                    '',
                    '复核提示：'
                ];
                this.insight.signals.forEach(item => lines.push('- [' + item.severity + '] ' + item.title + '：' + item.detail));
                lines.push('', '学生风险：');
                this.insight.riskStudents.forEach(item => lines.push('- ' + item.studentName + '：' + item.riskScore + ' 分，' + item.reasons.join('、')));
                this.downloadText(lines.join('\n'), 'quality-insights-' + this.selectedInsightAssignmentId + '.txt');
            },
            radarPointString(level) {
                if (!this.insight?.rubricDimensions?.length) return '';
                const centerX = 210;
                const centerY = 145;
                const radius = 104 * level;
                const count = this.insight.rubricDimensions.length;
                return this.insight.rubricDimensions.map((item, index) => {
                    const angle = -Math.PI / 2 + (Math.PI * 2 * index) / count;
                    return `${(centerX + Math.cos(angle) * radius).toFixed(1)},${(centerY + Math.sin(angle) * radius).toFixed(1)}`;
                }).join(' ');
            },
            severityLabel(severity) {
                return { HIGH: '高关注', MEDIUM: '需复核', LOW: '提示', INFO: '正常' }[severity] || severity;
            },
            riskClass(level) {
                return {
                    HIGH: 'risk-high',
                    MEDIUM: 'risk-medium',
                    LOW: 'risk-low'
                }[level] || 'risk-low';
            },
            distributionWidth(count) {
                const maximum = this.dashboard
                    ? Math.max(1, ...Object.values(this.dashboard.scoreDistribution))
                    : 1;
                return Math.max(4, Math.round((Number(count) / maximum) * 100)) + '%';
            },
            async loadUsers() {
                this.users = await this.request('/api/admin/users');
            },
            async createUser() {
                try {
                    await this.request('/api/admin/users', { method: 'POST', body: this.userForm });
                    this.userForm = { username: '', displayName: '', password: '', role: 'STUDENT' };
                    await Promise.all([this.loadUsers(), this.loadTeachers(), this.loadStudents()]);
                    this.showSuccess('账号已创建');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async toggleUser(user) {
                try {
                    await this.request('/api/admin/users/' + user.id + '/status?active=' + (!user.active), {
                        method: 'PUT'
                    });
                    await this.loadUsers();
                    this.showSuccess('账号状态已更新');
                } catch (error) {
                    this.showError(error.message);
                }
            },
            async loadAudit() {
                this.auditLogs = await this.request('/api/audit');
            },
            async markRead(item) {
                await this.request('/api/notifications/' + item.id + '/read', { method: 'POST' });
                item.read = true;
                this.unreadCount = Math.max(0, this.unreadCount - 1);
            },
            statusLabel(status) {
                return {
                    DRAFT: '草稿',
                    PUBLISHED: '已发布',
                    REVIEWING: '互评中',
                    GRADING: '评分中',
                    RELEASED: '已发布成绩',
                    ASSIGNED: '待互评',
                    COMPLETED: '已完成',
                    CANCELLED: '已取消'
                }[status] || status;
            },
            formatDate(value) {
                if (!value) return '—';
                const date = new Date(value);
                return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false });
            },
            showSuccess(text) {
                this.error = '';
                this.message = text;
                window.setTimeout(() => { this.message = ''; }, 4000);
            },
            showError(text) {
                this.message = '';
                this.error = text;
                window.setTimeout(() => { this.error = ''; }, 6000);
            },
            clearNotice() {
                this.message = '';
                this.error = '';
            }
        }
    });
})();
