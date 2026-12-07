<!-- Read-only recruiter-style profile of the reviewed CV facts, with section tabs and print support. -->
<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { dateLocale, t } from '../../i18n/index.js'
import { buildCvProfile, formatPeriod } from '../../utils/cv-profile.js'

const props = defineProps({
  professional: { type: Object, default: () => ({}) },
  photoUrl: { type: String, default: '' },
  // Hide name, photo and contact details, for example in anonymised reviews.
  anonymous: Boolean,
  status: { type: String, default: '' },
})
const profile = computed(() => buildCvProfile(props.professional, { photoUrl: props.photoUrl }))
const extraCount = computed(() => profile.value.languages.length + profile.value.other.length + profile.value.sections.length)
const tabs = computed(() => [
  { key: 'overview', label: 'Overview' },
  ...(props.anonymous ? [] : [{ key: 'contact', label: 'Contact' }]),
  { key: 'education', label: 'Education', count: profile.value.education.length },
  { key: 'experience', label: 'Experience', count: profile.value.experience.length },
  { key: 'projects', label: 'Projects', count: profile.value.projects.length },
  { key: 'skills', label: 'Skills', count: profile.value.skills.length },
  { key: 'more', label: 'Languages & more', count: extraCount.value },
])
const active = ref('overview')
watch(tabs, value => { if (!value.some(tab => tab.key === active.value)) active.value = 'overview' })
const uid = `cv-profile-${Math.random().toString(36).slice(2, 8)}`
const tabRefs = ref({})
// Keep the selected tab visible when the tab bar scrolls horizontally on small screens.
watch(active, key => tabRefs.value[key]?.scrollIntoView?.({ block: 'nearest', inline: 'nearest' }))
function move(event, index) {
  const keys = { ArrowRight: 1, ArrowLeft: -1, Home: -index, End: tabs.value.length - 1 - index }
  if (!(event.key in keys)) return
  event.preventDefault()
  const next = tabs.value[(index + keys[event.key] + tabs.value.length) % tabs.value.length]
  active.value = next.key
  tabRefs.value[next.key]?.focus()
}
const period = item => formatPeriod(item.start, item.end, item.current, dateLocale.value, t('Present'))
const lines = text => String(text || '').split(/\n+/).map(line => line.replace(/^[-•*·]\s*/, '').trim()).filter(Boolean)
const heroLinks = computed(() => profile.value.contacts.filter(item => item.href).slice(0, 4))
// The location is personal data, so anonymised profiles show only the headline.
const subHeadline = computed(() => [profile.value.headline, props.anonymous ? '' : profile.value.location].filter(Boolean).join(' · '))
// Pick the singular or plural message for a count.
const countLabel = (count, one, many) => t(count === 1 ? one : many, { count })
const icon = { EMAIL: '✉', PHONE: '☎', LINKEDIN: 'in', GITHUB: '⌥', WEBSITE: '↗' }

function cleanupPrint() { document.body.classList.remove('cv-profile-printing') }
function print() {
  document.body.classList.add('cv-profile-printing')
  window.addEventListener('afterprint', cleanupPrint, { once: true })
  window.print()
  // Some browsers return before printing finishes and never fire afterprint.
  setTimeout(cleanupPrint, 1000)
}
onBeforeUnmount(() => { globalThis.document?.body.classList.remove('cv-profile-printing') })
</script>

<template>
  <article class="cv-profile" :aria-label="$t('Candidate profile')">
    <div class="topline"><span>{{ $t('Recruiter candidate profile · extracted from CV') }}</span>
      <span class="actions"><span v-if="status" class="pill"><span class="dot" />{{ $t(status) }}</span>
        <button type="button" class="action" @click="print">⎙ {{ $t('Print profile') }}</button></span>
    </div>
    <section class="hero" :aria-label="$t('Candidate heading')">
      <img v-if="profile.photo && !anonymous" class="photo" :src="profile.photo" :alt="$t('Photo extracted from the CV')" />
      <div class="hero-text">
        <div class="eyebrow">{{ $t('Candidate profile') }}</div>
        <h1>{{ anonymous ? $t('Anonymised candidate') : profile.name || $t('Name not provided') }}</h1>
        <p v-if="subHeadline">{{ subHeadline }}</p>
        <div v-if="!anonymous && heroLinks.length" class="hero-links">
          <a v-for="link in heroLinks" :key="link.code + link.value" :href="link.href"
            :target="link.href.startsWith('http') ? '_blank' : undefined" rel="noopener noreferrer">{{ icon[link.code] || '•' }} {{ link.value }}</a>
        </div>
      </div>
    </section>

    <div v-if="profile.empty" class="card empty">{{ $t('No CV information to show yet. Add or confirm your CV information first.') }}</div>
    <template v-else>
      <div class="tabs-wrap"><nav class="tabs" role="tablist" :aria-label="$t('CV sections')">
        <button v-for="(tab, index) in tabs" :id="`${uid}-tab-${tab.key}`" :key="tab.key" :ref="el => tabRefs[tab.key] = el"
          type="button" class="tab" role="tab" :aria-selected="active === tab.key" :aria-controls="`${uid}-panel-${tab.key}`"
          :tabindex="active === tab.key ? 0 : -1" @click="active = tab.key" @keydown="move($event, index)">
          {{ $t(tab.label) }}<span v-if="tab.count" class="count">{{ tab.count }}</span>
        </button>
      </nav></div>

      <!-- v-show keeps every panel in the DOM so printing includes all sections. -->
      <section v-show="active === 'overview'" :id="`${uid}-panel-overview`" role="tabpanel" :aria-labelledby="`${uid}-tab-overview`" class="tabpanel">
        <div class="heading"><h2>{{ $t('Candidate overview') }}</h2><span class="sub">{{ $t('Based on the reviewed CV information') }}</span></div>
        <div class="rowstat">
          <div class="card"><div class="metric">{{ profile.stats.experience }}</div><div class="metric-label">{{ $t('Work experience') }}</div></div>
          <div class="card"><div class="metric">{{ profile.stats.projects }}</div><div class="metric-label">{{ $t('Projects listed') }}</div></div>
          <div class="card"><div class="metric">{{ profile.stats.skills }}</div><div class="metric-label">{{ $t('Skills listed') }}</div></div>
          <div class="card"><div class="metric">{{ profile.stats.years ?? profile.stats.languages }}</div>
            <div class="metric-label">{{ $t(profile.stats.years != null ? 'Relevant years' : 'Languages listed') }}</div></div>
        </div>
        <div class="grid">
          <section v-if="profile.summary" class="card wide"><div class="sectionlabel">{{ $t('Professional profile') }}</div>
            <p class="free-text">{{ profile.summary }}</p></section>
          <section class="card">
            <h3>{{ $t('Education') }}</h3>
            <template v-if="profile.education[0]"><p><strong>{{ profile.education[0].title }}</strong><span v-if="profile.education[0].subtitle"> — {{ profile.education[0].subtitle }}</span></p>
              <p v-if="profile.education.length > 1" class="meta">{{ countLabel(profile.education.length, '{count} education entry', '{count} education entries') }}</p></template>
            <p v-else class="muted">{{ $t('Not provided') }}</p>
          </section>
          <section class="card">
            <h3>{{ $t('Professional experience') }}</h3>
            <template v-if="profile.experience[0]"><p><strong>{{ profile.experience[0].title }}</strong></p>
              <p v-if="profile.experience[0].years != null">{{ $t('Relevant years') }}: {{ profile.experience[0].years }}</p>
              <p v-if="period(profile.experience[0])" class="meta">{{ period(profile.experience[0]) }}</p></template>
            <p v-else class="muted">{{ $t('Not provided') }}</p>
          </section>
          <section v-if="profile.projects.length" class="card wide"><h3>{{ $t('Project highlights') }}</h3>
            <div class="tags"><span v-for="(item, index) in profile.projects" :key="index" class="tag">{{ item.title }}</span></div></section>
          <section v-if="profile.skills.length" class="card wide"><h3>{{ $t('Key skills') }}</h3>
            <div class="tags"><span v-for="skill in profile.skills.slice(0, 12)" :key="skill" class="tag">{{ skill }}</span></div></section>
        </div>
      </section>

      <section v-if="!anonymous" v-show="active === 'contact'" :id="`${uid}-panel-contact`" role="tabpanel" :aria-labelledby="`${uid}-tab-contact`" class="tabpanel">
        <div class="heading"><h2>{{ $t('Contact information') }}</h2><span class="sub">{{ $t('As provided in the CV') }}</span></div>
        <div class="grid"><section class="card wide">
          <div v-if="profile.name" class="fact"><div class="lab">{{ $t('Full name') }}</div><div class="val">{{ profile.name }}</div></div>
          <div v-for="item in profile.contacts" :key="item.code + item.value" class="fact"><div class="lab">{{ $t(item.label) }}</div>
            <div class="val"><a v-if="item.href" :href="item.href" :target="item.href.startsWith('http') ? '_blank' : undefined" rel="noopener noreferrer">{{ item.value }}</a><template v-else>{{ item.value }}</template></div></div>
          <p v-if="!profile.name && !profile.contacts.length" class="muted">{{ $t('Not provided') }}</p>
        </section></div>
      </section>

      <section v-show="active === 'education'" :id="`${uid}-panel-education`" role="tabpanel" :aria-labelledby="`${uid}-tab-education`" class="tabpanel">
        <div class="heading"><h2>{{ $t('Education') }}</h2><span class="sub">{{ countLabel(profile.education.length, '{count} education entry', '{count} education entries') }}</span></div>
        <div class="grid"><section class="card wide">
          <div v-for="(item, index) in profile.education" :key="index" class="entry">
            <div class="entry-head"><div><h3>{{ item.title || item.subtitle }}</h3><div v-if="item.title && item.subtitle" class="subtitle">{{ item.subtitle }}</div></div></div>
            <ul v-if="lines(item.details).length" class="item-list"><li v-for="(line, lineIndex) in lines(item.details)" :key="lineIndex">{{ line }}</li></ul>
          </div>
          <p v-if="profile.groupDetails.education" class="free-text">{{ profile.groupDetails.education }}</p>
          <p v-if="!profile.education.length && !profile.groupDetails.education" class="muted">{{ $t('Not provided') }}</p>
        </section></div>
      </section>

      <section v-show="active === 'experience'" :id="`${uid}-panel-experience`" role="tabpanel" :aria-labelledby="`${uid}-tab-experience`" class="tabpanel">
        <div class="heading"><h2>{{ $t('Professional experience') }}</h2><span class="sub">{{ countLabel(profile.experience.length, '{count} work experience entry', '{count} work experience entries') }}</span></div>
        <div class="grid"><section class="card wide">
          <div v-for="(item, index) in profile.experience" :key="index" class="entry">
            <div class="entry-head"><div><h3>{{ item.title }}</h3>
              <div v-if="item.years != null" class="subtitle">{{ $t('Relevant years') }}: {{ item.years }}</div></div>
              <div v-if="period(item)" class="period">{{ period(item) }}</div></div>
            <ul v-if="lines(item.details).length" class="item-list"><li v-for="(line, lineIndex) in lines(item.details)" :key="lineIndex">{{ line }}</li></ul>
            <div v-if="item.tags.length" class="tags"><span v-for="tag in item.tags" :key="tag" class="tag">{{ tag }}</span></div>
          </div>
          <p v-if="profile.groupDetails.experience" class="free-text">{{ profile.groupDetails.experience }}</p>
          <p v-if="!profile.experience.length && !profile.groupDetails.experience" class="muted">{{ $t('Not provided') }}</p>
        </section></div>
      </section>

      <section v-show="active === 'projects'" :id="`${uid}-panel-projects`" role="tabpanel" :aria-labelledby="`${uid}-tab-projects`" class="tabpanel">
        <div class="heading"><h2>{{ $t('Projects') }}</h2><span class="sub">{{ countLabel(profile.projects.length, '{count} project', '{count} projects') }}</span></div>
        <div class="grid">
          <section v-for="(item, index) in profile.projects" :key="index" class="card wide"><div class="entry">
            <div class="entry-head"><div><h3>{{ item.title }}</h3></div></div>
            <ul v-if="lines(item.details).length" class="item-list"><li v-for="(line, lineIndex) in lines(item.details)" :key="lineIndex">{{ line }}</li></ul>
            <div v-if="item.tags.length" class="tags"><span v-for="tag in item.tags" :key="tag" class="tag">{{ tag }}</span></div>
          </div></section>
          <section v-if="profile.groupDetails.projects" class="card wide"><p class="free-text">{{ profile.groupDetails.projects }}</p></section>
          <section v-if="!profile.projects.length && !profile.groupDetails.projects" class="card wide"><p class="muted">{{ $t('Not provided') }}</p></section>
        </div>
      </section>

      <section v-show="active === 'skills'" :id="`${uid}-panel-skills`" role="tabpanel" :aria-labelledby="`${uid}-tab-skills`" class="tabpanel">
        <div class="heading"><h2>{{ $t('Skills') }}</h2><span class="sub">{{ countLabel(profile.skills.length, '{count} skill', '{count} skills') }}</span></div>
        <div class="grid"><section class="card wide"><h3>{{ $t('Listed in the CV skills section') }}</h3>
          <div v-if="profile.skills.length" class="tags"><span v-for="skill in profile.skills" :key="skill" class="tag">{{ skill }}</span></div>
          <p v-else class="muted">{{ $t('Not provided') }}</p>
        </section>
        <section v-if="profile.mentionedSkills.length" class="card wide"><h3>{{ $t('Also mentioned in experience or projects') }}</h3>
          <div class="tags"><span v-for="skill in profile.mentionedSkills" :key="skill" class="tag soft">{{ skill }}</span></div>
        </section></div>
      </section>

      <section v-show="active === 'more'" :id="`${uid}-panel-more`" role="tabpanel" :aria-labelledby="`${uid}-tab-more`" class="tabpanel">
        <div class="heading"><h2>{{ $t('Languages, interests & associations') }}</h2><span class="sub">{{ $t('Additional CV information') }}</span></div>
        <div class="grid">
          <section class="card"><h3>{{ $t('Languages') }}</h3>
            <div v-for="item in profile.languages" :key="item.name" class="fact"><div class="lab">{{ $t(item.name) }}</div><div class="val">{{ item.level ? $t(item.level) : '—' }}</div></div>
            <p v-if="profile.groupDetails.languages" class="free-text">{{ profile.groupDetails.languages }}</p>
            <p v-if="!profile.languages.length && !profile.groupDetails.languages" class="muted">{{ $t('Not provided') }}</p>
          </section>
          <section v-for="group in profile.other" :key="group.label" class="card"><h3>{{ $t(group.label) }}</h3>
            <ul class="item-list"><li v-for="(line, index) in group.items" :key="index">{{ line }}</li></ul></section>
          <section v-for="section in profile.sections" :key="section.name" class="card wide"><h3>{{ section.name }}</h3>
            <ul class="item-list"><li v-for="(line, lineIndex) in lines(section.text)" :key="lineIndex">{{ line }}</li></ul></section>
        </div>
      </section>
      <footer class="footer"><span>{{ $t('Source: reviewed CV information · not independently verified') }}</span>
        <button type="button" class="action" @click="print">{{ $t('Print / save all tabs') }}</button></footer>
    </template>
  </article>
</template>

<style scoped>
.cv-profile { --ink: var(--sr-ink); --ink2: var(--sr-text-muted); --accent: var(--sr-primary); --line: var(--sr-border);
  color: var(--ink); font-size: 15px; line-height: 1.5; }
.cv-profile a { color: var(--accent); text-decoration: none; } .cv-profile a:hover { text-decoration: underline; }
.topline { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px; color: var(--ink2); font-size: 12px; font-weight: 700; letter-spacing: .09em; text-transform: uppercase; margin-bottom: 14px; }
.actions { display: inline-flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.pill { display: inline-flex; align-items: center; gap: 7px; background: #eaf3ef; color: #0c7862; padding: 6px 10px; border-radius: 22px; font-size: 11px; letter-spacing: .03em; }
.dot { width: 7px; height: 7px; border-radius: 50%; background: #2a966c; }
.action { display: inline-flex; align-items: center; gap: 6px; padding: 8px 13px; border: 1px solid var(--sr-border-strong); background: #fff; color: var(--sr-primary-dark); border-radius: 9px; font: inherit; font-size: 12px; font-weight: 700; letter-spacing: normal; text-transform: none; cursor: pointer; }
.action:hover { background: var(--sr-primary-50); }
.hero { display: flex; gap: 26px; background: linear-gradient(135deg, var(--isep-navy, #0e2147), var(--sr-primary)); color: #fff; padding: 28px 30px; border-radius: 18px; box-shadow: 0 12px 26px rgb(14 33 71 / 10%); position: relative; overflow: hidden; }
.hero::after { content: ''; position: absolute; left: 0; right: 0; bottom: 0; height: 4px; background: linear-gradient(90deg, var(--sr-accent), var(--sr-accent-yellow, #ffcc00)); }
.photo { width: 112px; height: 140px; object-fit: cover; border-radius: 13px; border: 3px solid rgb(255 255 255 / 20%); flex: 0 0 auto; background: #fff; }
.hero-text { min-width: 0; }
.hero h1 { font-size: clamp(24px, 4vw, 34px); line-height: 1.15; margin: 1px 0 8px; font-weight: 760; color: #fff; overflow-wrap: anywhere; }
.hero p { color: #d3dff2; margin: 0; max-width: 700px; }
.eyebrow { font-size: 11px; font-weight: 700; letter-spacing: .12em; color: #b0c9ee; text-transform: uppercase; margin-bottom: 10px; }
.hero-links { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 17px; }
.cv-profile .hero-links a { color: #fff; border: 1px solid rgb(255 255 255 / 32%); border-radius: 9px; padding: 6px 10px; font-size: 13px; overflow-wrap: anywhere; }
.cv-profile .hero-links a:hover { background: rgb(255 255 255 / 14%); text-decoration: none; }
.tabs-wrap { position: sticky; top: 64px; z-index: 3; background: var(--sr-page); padding: 18px 0 10px; }
.tabs { display: flex; gap: 5px; padding: 6px; background: #fff; border: 1px solid var(--line); border-radius: 13px; overflow-x: auto; box-shadow: 0 4px 12px rgb(14 33 71 / 4%); }
.tab { appearance: none; border: 0; background: transparent; color: var(--ink2); padding: 10px 14px; white-space: nowrap; border-radius: 9px; cursor: pointer; font: inherit; font-size: 13px; font-weight: 650; display: inline-flex; align-items: center; gap: 7px; }
.tab:hover { background: var(--sr-primary-50); }
.tab[aria-selected="true"] { background: var(--accent); color: #fff; box-shadow: 0 3px 8px rgb(31 79 168 / 24%); }
.tab:focus-visible, .action:focus-visible { outline: 3px solid var(--sr-accent); outline-offset: 2px; }
.count { font-size: 11px; opacity: .75; }
.tabpanel { padding-top: 12px; }
.heading { display: flex; justify-content: space-between; align-items: baseline; flex-wrap: wrap; gap: 10px; margin-bottom: 15px; }
.heading h2 { margin: 0; font-size: 21px; color: var(--ink); letter-spacing: -.02em; }
.sub { font-size: 12px; color: var(--ink2); }
.grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.card { background: #fff; border: 1px solid var(--line); border-radius: 15px; padding: 22px 23px; box-shadow: 0 4px 16px rgb(14 33 71 / 3%); min-width: 0; }
.card.wide { grid-column: 1 / -1; }
.card.empty { margin-top: 18px; color: var(--ink2); }
.card h3 { margin: 0 0 9px; font-size: 17px; color: var(--ink); }
.card p { margin: 4px 0 0; color: var(--sr-text-secondary); overflow-wrap: anywhere; }
.meta { color: var(--ink2) !important; font-size: 12px; font-weight: 650; }
.muted { color: var(--ink2) !important; }
.free-text { white-space: pre-line; margin-top: 12px !important; }
.entry { border-bottom: 1px solid var(--line); padding: 0 0 18px; margin: 0 0 18px; }
.entry:last-of-type { border: 0; padding-bottom: 0; margin-bottom: 0; }
.entry-head { display: flex; justify-content: space-between; gap: 15px; align-items: start; }
.entry-head h3 { font-size: 18px; line-height: 1.3; margin: 0 0 4px; overflow-wrap: anywhere; }
.period { background: var(--sr-primary-50); color: var(--sr-primary-dark); font-size: 12px; font-weight: 700; border-radius: 7px; padding: 5px 9px; white-space: nowrap; }
.subtitle { color: var(--ink2); font-size: 13px; margin-bottom: 6px; }
.item-list { margin: 10px 0 0; padding-left: 20px; color: var(--sr-text-secondary); }
.item-list li { padding-left: 3px; margin: 6px 0; overflow-wrap: anywhere; }
.tags { display: flex; gap: 8px; flex-wrap: wrap; margin: 10px 0 0; }
.tag { font-size: 12px; background: var(--sr-primary-50); color: var(--sr-text); border: 1px solid var(--sr-primary-100); padding: 5px 9px; border-radius: 6px; }
.fact { padding: 14px 0; border-top: 1px solid var(--line); } .fact:first-of-type { border-top: 0; padding-top: 0; }
.lab { font-size: 11px; color: var(--ink2); text-transform: uppercase; font-weight: 700; letter-spacing: .05em; margin-bottom: 4px; }
.val { font-size: 15px; overflow-wrap: anywhere; }
.rowstat { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 16px; }
.rowstat .card { padding: 17px 20px; }
.metric { font-size: 25px; font-weight: 780; color: var(--accent); line-height: 1.15; }
.sectionlabel { font-size: 12px; color: var(--ink2); text-transform: uppercase; letter-spacing: .08em; font-weight: 700; margin-bottom: 10px; }
.tag.soft { background: #fff; border-color: var(--line); color: var(--ink2); }
.footer { color: var(--ink2); font-size: 12px; margin-top: 24px; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 10px; }
.metric-label { color: var(--ink2); font-size: 12px; margin-top: 7px; }
@media (max-width: 650px) {
  .hero { padding: 20px; gap: 15px; } .photo { width: 75px; height: 100px; }
  .hero-links a { font-size: 11px; } .grid { grid-template-columns: 1fr; } .rowstat { grid-template-columns: repeat(2, 1fr); }
  .entry-head { flex-direction: column; gap: 7px; } .card { padding: 17px; } .tabs-wrap { top: 56px; padding-top: 12px; }
}
@media print {
  .cv-profile { font-size: 11px; }
  .hero { background: #fff !important; color: #111; box-shadow: none; border: 1px solid #aaa; padding: 12px; }
  .hero::after, .topline, .tabs-wrap, .rowstat, .footer { display: none !important; }
  .hero h1, .hero p, .eyebrow, .cv-profile .hero-links a { color: #111 !important; border-color: #aaa; }
  .tabpanel { display: block !important; break-inside: avoid; padding-top: 13px; }
  .card { box-shadow: none; padding: 13px; break-inside: avoid; } .grid { gap: 9px; } .heading h2 { font-size: 16px; } .entry { break-inside: avoid; }
}
</style>

<style>
/* While printing the profile, hide the surrounding application and review controls. */
@media print {
  body.cv-profile-printing * { visibility: hidden; }
  body.cv-profile-printing .cv-profile, body.cv-profile-printing .cv-profile * { visibility: visible; }
  body.cv-profile-printing .cv-profile { position: absolute; left: 0; top: 0; width: 100%; }
  body.cv-profile-printing header, body.cv-profile-printing footer { display: none; }
}
</style>
