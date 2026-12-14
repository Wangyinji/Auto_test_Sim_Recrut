import { t } from '../i18n/index.js'
import { createRouter, createWebHistory } from 'vue-router'
import { pinia } from '../store/index.js'
import { useAuthStore } from '../store/modules/auth.js'
import { authGuardDestination } from '../utils/auth-navigation.js'

const candidate = title => ({ title, requiresSession: true, role: 'Candidate' })
const admin = title => ({ title, requiresSession: true, role: 'Admin' })

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/login' },
    { path: '/login', name: 'Login', component: () => import('../views/auth/LoginView.vue'), meta: { title: 'Sign in' } },
    { path: '/register', name: 'Register', component: () => import('../views/auth/RegisterView.vue'), meta: { title: 'Create an account' } },
    { path: '/forgot-password', name: 'ForgotPassword', component: () => import('../views/auth/ForgotPasswordView.vue'), meta: { title: 'Reset password' } },
    { path: '/dashboard', name: 'Dashboard', component: () => import('../views/DashboardView.vue'), meta: { title: 'Dashboard', requiresSession: true } },

    // Visitors may browse published jobs; starting a simulation asks them to sign in.
    { path: '/candidate/jobs', name: 'PublishedJobs', component: () => import('../views/candidate/jobs/index.vue'), meta: { title: 'Published jobs', public: true } },
    { path: '/candidate/jobs/:jobId', name: 'JobDetail', component: () => import('../views/candidate/jobs/detail.vue'), meta: { title: 'Job details', public: true } },

    { path: '/candidate/resumes', name: 'MyResumes', component: () => import('../views/candidate/ResumeUpload.vue'), meta: candidate('My CVs') },
    { path: '/candidate/resumes/:id', name: 'ResumeReview', component: () => import('../views/candidate/ResumeReview.vue'), meta: candidate('Review your CV') },
    { path: '/candidate/cases', name: 'MySimulations', component: () => import('../views/candidate/cases/index.vue'), meta: candidate('My simulations') },
    { path: '/candidate/cases/:caseId/upload', name: 'CvUpload', component: () => import('../views/candidate/cases/upload.vue'), meta: candidate('Upload your CV') },
    { path: '/candidate/cases/:caseId/review', name: 'CvReview', component: () => import('../views/candidate/cases/review.vue'), meta: candidate('Review your CV') },
    { path: '/candidate/cases/:caseId/progress', name: 'SimulationProgress', component: () => import('../views/candidate/cases/progress.vue'), meta: candidate('Simulation progress') },
    { path: '/candidate/cases/:caseId/result', name: 'SimulationResults', component: () => import('../views/candidate/cases/result.vue'), meta: candidate('Simulation results') },

    { path: '/admin/jobs', name: 'AdminJobs', component: () => import('../views/admin/jobs/index.vue'), meta: admin('Job management') },
    { path: '/admin/jobs/:jobId/versions', name: 'AdminJobVersions', component: () => import('../views/admin/jobs/versions.vue'), meta: admin('Job versions') },
    ...[
      ['/admin/jobs/new', 'AdminJobNew'],
      ['/admin/jobs/:jobId/edit', 'AdminJobEdit'],
      ['/admin/jobs/:jobId/requirements', 'AdminJobRequirements'],
      ['/admin/jobs/:jobId/weights', 'AdminJobWeights'],
    ].map(([path, name]) => ({ path, name, component: () => import('../views/admin/jobs/wizard.vue'), meta: admin('Job configuration') })),
    { path: '/admin/users', name: 'AdminUsers', component: () => import('../views/admin/identity.vue'), meta: admin('User Management') },
    { path: '/admin/roles', name: 'AdminRoles', component: () => import('../views/admin/identity.vue'), meta: admin('Roles and Permissions') },

    { path: '/403', name: 'Forbidden', component: () => import('../views/error/ForbiddenView.vue'), meta: { title: 'Access denied', requiresSession: true } },
    { path: '/404', name: 'NotFound', component: () => import('../views/error/NotFoundView.vue'), meta: { title: 'Page not found' } },
    { path: '/:pathMatch(.*)*', name: 'NotFoundFallback', component: () => import('../views/error/NotFoundView.vue'), meta: { title: 'Page not found' } },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

// The guard only improves navigation; server permissions remain authoritative.
router.beforeEach(async (to) => {
  const auth = useAuthStore(pinia)
  try { await auth.restoreSession() } catch { auth.currentUser = null }
  return authGuardDestination(to, auth, path => router.resolve(path))
})

router.afterEach((to, _from, failure) => {
  if (failure) return
  document.title = `${t(to.meta.title || 'SimRecrut')} | SimRecrut`
})

export default router
