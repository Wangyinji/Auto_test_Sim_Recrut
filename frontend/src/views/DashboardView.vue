<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import StatusLayout from '../layouts/StatusLayout.vue'
import { useAuthStore } from '../store/modules/auth.js'

const auth = useAuthStore()
const router = useRouter()

// Stroke icons drawn on a 24px grid; decorative only.
const icons = {
  briefcase: 'M4 8h16v11H4zM9 8V5h6v3M4 13h16',
  flow: 'M5 6h6v5H5zM13 13h6v5h-6zM8 11v4h5M16 13V9h-5',
  file: 'M7 3h7l4 4v14H7zM14 3v4h4M10 12h5M10 16h5',
  plus: 'M12 5v14M5 12h14',
  people: 'M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM3 20c0-3 3-5 6-5s6 2 6 5M16 5a3 3 0 0 1 0 6M18 15c2 1 3 3 3 5',
  shield: 'M12 3l7 3v6c0 4-3 7-7 9-4-2-7-5-7-9V6zM9 12l2 2 4-4',
}

const workspaces = [
  { role: 'Candidate', label: 'Candidate workspace',
    summary: 'Explore published jobs, upload your CV and follow each simulation to its results.',
    links: [
      { to: 'PublishedJobs', title: 'Browse published jobs', text: 'See open positions and start a simulation.', icon: 'briefcase' },
      { to: 'MySimulations', title: 'My simulations', text: 'Track progress and read your matching score.', icon: 'flow' },
      { to: 'MyResumes', title: 'My CVs', text: 'Upload a PDF and confirm the extracted facts.', icon: 'file' },
    ] },
  { role: 'Admin', label: 'Administration',
    summary: 'Manage the preset jobs and the user accounts.',
    links: [
      { to: 'AdminJobs', title: 'Job Management', text: 'Drafts, published versions and history.', icon: 'briefcase' },
      { to: 'AdminJobNew', title: 'Create Job', text: 'Set requirements and criterion weights.', icon: 'plus' },
      { to: 'AdminUsers', title: 'Manage users', text: 'Account status and role assignments.', icon: 'people' },
      { to: 'AdminRoles', title: 'Roles and Permissions', text: 'Module permissions by role.', icon: 'shield' },
    ] },
]

const available = computed(() => workspaces.filter(workspace => auth.hasRole(workspace.role)))
const primary = computed(() => available.value[0])
// A user holding several roles sees each shared destination once.
const links = computed(() => {
  const seen = new Set()
  return available.value.flatMap(workspace => workspace.links).filter(link => !seen.has(link.to) && seen.add(link.to))
})
</script>

<template>
  <StatusLayout>
    <div class="dashboard">
      <section class="hero">
        <div class="hero-copy">
          <span class="role-badge">{{ $t(primary?.label || 'Signed in') }}</span>
          <h1>{{ $t('Welcome, {name}', { name: auth.currentUser?.displayName || '' }) }}</h1>
          <p>{{ $t(primary?.summary || 'You are signed in to SimRecrut. Choose a workspace to continue.') }}</p>
        </div>
        <svg class="hero-art" viewBox="0 0 220 160" aria-hidden="true">
          <rect x="18" y="22" width="150" height="104" rx="12" class="art-panel" />
          <rect x="34" y="42" width="60" height="8" rx="4" class="art-line" />
          <rect x="34" y="60" width="96" height="6" rx="3" class="art-soft" />
          <rect x="34" y="74" width="80" height="6" rx="3" class="art-soft" />
          <rect x="34" y="96" width="18" height="16" rx="3" class="art-bar" />
          <rect x="58" y="86" width="18" height="26" rx="3" class="art-bar" />
          <rect x="82" y="78" width="18" height="34" rx="3" class="art-accent" />
          <circle cx="172" cy="104" r="30" class="art-ring" />
          <path d="M160 104l9 9 17-18" class="art-check" />
        </svg>
      </section>

      <section class="quick" aria-labelledby="quick-access-title">
        <h2 id="quick-access-title">{{ $t('Quick access') }}</h2>
        <div class="cards">
          <button v-for="link in links" :key="link.to" type="button" class="card" @click="router.push({ name: link.to })">
            <span class="card-icon">
              <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="icons[link.icon]" /></svg>
            </span>
            <span class="card-body">
              <strong>{{ $t(link.title) }}</strong>
              <span>{{ $t(link.text) }}</span>
            </span>
            <svg class="card-arrow" viewBox="0 0 24 24" aria-hidden="true"><path d="M9 6l6 6-6 6" /></svg>
          </button>
        </div>
      </section>

    </div>
  </StatusLayout>
</template>

<style scoped>
.dashboard { display: grid; gap: 32px; width: 100%; max-width: 1136px; margin: 0 auto; align-self: flex-start; }
.hero {
  position: relative; overflow: hidden; display: flex; align-items: center; justify-content: space-between; gap: 32px;
  padding: 40px 44px; color: #fff; border-radius: var(--sr-radius-lg); box-shadow: var(--sr-shadow-lg);
  background: radial-gradient(circle at 85% 20%, rgb(255 255 255 / 10%), transparent 40%), linear-gradient(120deg, var(--isep-navy) 0%, var(--sr-primary-dark) 55%, var(--sr-primary) 100%);
}
.hero::after { content: ''; position: absolute; inset: auto 0 0; height: 5px; background: var(--sr-brand-gradient); }
.hero-copy { max-width: 620px; }
.role-badge {
  display: inline-block; padding: 5px 12px; font-size: 13px; font-weight: 600; color: var(--sr-accent-yellow);
  background: rgb(255 255 255 / 10%); border: 1px solid rgb(255 255 255 / 18%); border-radius: 999px;
}
h1 { margin: 16px 0 10px; font-size: 34px; line-height: 1.2; letter-spacing: -0.6px; color: #fff; }
.hero p { margin: 0; font-size: 16px; line-height: 1.7; color: rgb(255 255 255 / 80%); }
.hero-art { flex: none; width: 220px; height: 160px; }
.art-panel { fill: rgb(255 255 255 / 10%); stroke: rgb(255 255 255 / 22%); }
.art-line { fill: rgb(255 255 255 / 85%); }
.art-soft { fill: rgb(255 255 255 / 30%); }
.art-bar { fill: var(--sr-primary-200); }
.art-accent { fill: var(--sr-accent); }
.art-ring { fill: var(--isep-white); stroke: var(--sr-accent-yellow); stroke-width: 4; }
.art-check { fill: none; stroke: var(--sr-primary); stroke-width: 6; stroke-linecap: round; stroke-linejoin: round; }

h2 { margin: 0 0 16px; font-size: 18px; color: var(--sr-ink); }
.cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 16px; }
.card {
  display: flex; align-items: flex-start; gap: 16px; padding: 22px 20px; text-align: left; font: inherit; cursor: pointer;
  background: var(--sr-surface); border: 1px solid var(--sr-border); border-radius: var(--sr-radius-lg); box-shadow: var(--sr-shadow-sm);
  transition: border-color .15s, box-shadow .15s, transform .15s;
}
.card:hover, .card:focus-visible { border-color: var(--sr-primary-200); box-shadow: var(--sr-shadow); transform: translateY(-2px); outline: none; }
.card:focus-visible { box-shadow: 0 0 0 3px var(--sr-primary-100), var(--sr-shadow); }
.card-icon { display: grid; place-items: center; flex: none; width: 44px; height: 44px; color: var(--sr-primary); background: var(--sr-primary-50); border-radius: 12px; }
.card:nth-child(4n + 2) .card-icon { color: var(--sr-accent-strong); background: var(--sr-accent-50); }
.card-icon svg, .card-arrow { width: 22px; height: 22px; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
.card-body { display: grid; flex: 1; gap: 6px; min-width: 0; }
.card-body strong { font-size: 16px; color: var(--sr-ink); }
.card-body span { font-size: 14px; line-height: 1.5; color: var(--sr-text-muted); }
.card-arrow { flex: none; margin-top: 12px; color: var(--sr-text-subtle); transition: color .15s, transform .15s; }
.card:hover .card-arrow { color: var(--sr-primary); transform: translateX(3px); }

@media (max-width: 760px) {
  .hero { padding: 28px 24px 32px; }
  .hero-art { display: none; }
  h1 { font-size: 26px; }
}
</style>
