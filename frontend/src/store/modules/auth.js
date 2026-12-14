import { defineStore } from 'pinia'
import { nextTick } from 'vue'
import { getToken } from '../../utils/auth.js'
import useUserStore from './user.js'
import { useCasesStore } from './cases.js'

const roleLabels = { admin: 'Admin', candidate: 'Candidate' }

// Identity comes from the Java service; the browser never grants itself a role.
export const useAuthStore = defineStore('auth', {
  state: () => ({ currentUser: null }),
  getters: {
    isSignedIn: (state) => Boolean(state.currentUser),
  },
  actions: {
    hasRole(role) {
      return (this.currentUser?.roles || []).some(value => String(value).toLowerCase() === role.toLowerCase())
    },
    async restoreSession() {
      const user = useUserStore()
      if (!getToken()) { this.currentUser = null; user.$reset(); user.token = ''; return }
      if (!user.loaded) await user.GetInfo()
      const role = user.roles.map(value => roleLabels[String(value).toLowerCase()]).find(Boolean) || 'Connected'
      const identity = { username: user.username, displayName: user.name, role, roles: user.roles }
      if (JSON.stringify(this.currentUser) !== JSON.stringify(identity)) this.currentUser = identity
    },
    async login(credentials) {
      await useUserStore().Login({ identifier: credentials.identifier.trim(), password: credentials.password })
      await this.restoreSession()
    },
    async logout() {
      try { await useUserStore().LogOut() } finally {
        useCasesStore().clearCases()
        this.currentUser = null
        // App removes private RouterViews before callers navigate away.
        await nextTick()
      }
    },
  },
})
