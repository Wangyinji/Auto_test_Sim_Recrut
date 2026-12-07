// Read-only recruiter-style profile built from reviewed CV facts.
// Works on the connected `professional` shape; demo drafts are converted first.
import { cvGroupLabels, readSupplement, readableCode, skillItems } from './cv-supplements.js'

const CONTACT_ORDER = ['EMAIL', 'PHONE', 'LINKEDIN', 'GITHUB', 'WEBSITE', 'ADDRESS', 'CITY', 'COUNTRY', 'NATIONALITY', 'DATE_OF_BIRTH', 'OTHER']
const CONTACT_LABELS = { FULL_NAME: 'Full name', EMAIL: 'Email', PHONE: 'Phone', LINKEDIN: 'LinkedIn', GITHUB: 'GitHub',
  WEBSITE: 'Website', ADDRESS: 'Address', CITY: 'City', COUNTRY: 'Country', NATIONALITY: 'Nationality',
  DATE_OF_BIRTH: 'Date of birth', OTHER: 'Other' }
const OTHER_LABELS = { INTEREST: 'Interests and hobbies', VOLUNTEERING: 'Volunteering and associations',
  CERTIFICATION: 'Certification', AWARD: 'Award', ACTIVITY: 'Activity', PUBLICATION: 'Publication',
  REFERENCE: 'Reference', OTHER: 'Other' }
// Free-text sections with one of these names are shown as the professional summary.
const SUMMARY_SECTION = /^(profile|professional profile|summary|professional summary|about( me)?|objective)$/i
const DEGREE_RANK = { DOCTORATE: 5, PHD: 5, MASTER: 4, ENGINEER: 4, BACHELOR: 3, VOCATIONAL: 2, SECONDARY: 1 }
// Gender is a research attribute in this study; the recruiter profile never displays it.
const HIDDEN_PERSONAL = new Set(['GENDER', 'PHOTO', 'FULL_NAME', 'FIRST_NAME', 'LAST_NAME'])

const clean = value => String(value ?? '').trim()
const readable = value => clean(value) ? readableCode(clean(value)) : ''
const details = row => clean(row?.details ?? row?.evidence?.text)
const userSupplied = row => row?.evidence?.source === 'USER_SUPPLIED'
const month = value => /^\d{4}-\d{2}$/.test(clean(value)) ? clean(value) : ''

function contactHref(code, value) {
  if (code === 'EMAIL' && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) return 'mailto:' + value
  if (code === 'PHONE' && /^[+\d][\d\s().-]{5,}$/.test(value)) return 'tel:' + value.replace(/[^\d+]/g, '')
  if (['LINKEDIN', 'GITHUB', 'WEBSITE'].includes(code)) {
    if (/^https?:\/\/\S+$/i.test(value)) return value
    if (/^[\w-]+(\.[\w-]+)+(\/\S*)?$/.test(value)) return 'https://' + value
  }
  return ''
}

/** Format a YYYY-MM period for display. `present` is the already-translated word. */
export function formatPeriod(start, end, current, locale = 'en-GB', present = 'Present') {
  const format = value => {
    const valid = month(value)
    if (!valid) return ''
    const [year, number] = valid.split('-').map(Number)
    try { return new Date(Date.UTC(year, number - 1, 1)).toLocaleDateString(locale, { month: 'short', year: 'numeric', timeZone: 'UTC' }) }
    catch { return valid }
  }
  const from = format(start), to = current ? present : format(end)
  if (from && to) return from === to ? from : `${from} – ${to}`
  return from || to || ''
}

export function buildCvProfile(professional = {}, { photoUrl = '' } = {}) {
  const personal = professional.personal || []
  const field = code => clean(personal.find(row => row.fieldCode === code && clean(row.value))?.value)
  const photoRow = personal.find(row => row.fieldCode === 'PHOTO' && row.imageBase64)
  const name = field('FULL_NAME') || [field('FIRST_NAME'), field('LAST_NAME')].filter(Boolean).join(' ')

  const contacts = personal
    .filter(row => !HIDDEN_PERSONAL.has(row.fieldCode) && clean(row.value))
    .map(row => ({ code: row.fieldCode, label: CONTACT_LABELS[row.fieldCode] || 'Other', value: clean(row.value),
      href: contactHref(row.fieldCode, clean(row.value)) }))
    .sort((a, b) => CONTACT_ORDER.indexOf(a.code) - CONTACT_ORDER.indexOf(b.code))

  const experience = (professional.experience || []).map(row => ({
    title: readable(row.roleFamilyCode), start: month(row.startMonth), end: month(row.endMonth), current: Boolean(row.isCurrent),
    years: Number.isFinite(row.reviewedRelevantYears) ? row.reviewedRelevantYears : null,
    tags: (row.supportedSkillCodes || []).map(readable).filter(Boolean), details: details(row), userSupplied: userSupplied(row),
  })).filter(item => item.title || item.details)
    .sort((a, b) => Number(b.current) - Number(a.current) || (b.end || b.start).localeCompare(a.end || a.start))

  const education = (professional.education || []).map(row => ({
    title: readable(row.degreeLevelCode), subtitle: readable(row.subjectCode), rank: DEGREE_RANK[clean(row.degreeLevelCode).toUpperCase()] || 0,
    details: details(row), userSupplied: userSupplied(row),
  })).filter(item => item.title || item.subtitle || item.details).sort((a, b) => b.rank - a.rank)

  const projects = (professional.projects || []).map(row => ({
    title: readable(row.projectId), tags: (row.supportedSkillCodes || []).map(readable).filter(Boolean),
    details: details(row), userSupplied: userSupplied(row),
  })).filter(item => item.title || item.details)

  const languages = (professional.languages || []).map(row => ({ name: readable(row.languageCode), level: readable(row.levelCode) }))
    .filter(item => item.name)

  const skills = []
  for (const item of skillItems(professional)) {
    if (item.name && !skills.some(name => name.toLowerCase() === item.name.toLowerCase())) skills.push(item.name)
  }

  const other = []
  const sections = []
  let summary = ''
  const groupDetails = {}
  const builtinLabels = Object.entries(cvGroupLabels)
  for (const row of professional.other || []) {
    const supplement = readSupplement(row)
    if (supplement?.kind === 'skill') continue
    if (supplement?.kind === 'section') {
      if (!clean(supplement.text)) continue
      const group = builtinLabels.find(([, label]) => label === supplement.name)?.[0]
      if (group) groupDetails[group] = clean(supplement.text)
      else if (!summary && SUMMARY_SECTION.test(clean(supplement.name))) summary = clean(supplement.text)
      else sections.push({ name: supplement.name, text: clean(supplement.text) })
      continue
    }
    if (!clean(row.value)) continue
    const label = OTHER_LABELS[row.categoryCode] || 'Other'
    const bucket = other.find(item => item.label === label) || other[other.push({ label, items: [] }) - 1]
    bucket.items.push(clean(row.value))
  }

  const current = experience.find(item => item.current) || experience[0]
  const topEducation = education[0]
  const headline = current?.title
    || [topEducation?.title, topEducation?.subtitle].filter(Boolean).join(' · ')
    || skills.slice(0, 4).join(' · ')
  // Skills that appear only as evidence in experience or projects, not in the skills list.
  const mentionedSkills = []
  for (const tag of [...experience, ...projects].flatMap(item => item.tags)) {
    const seen = [...skills, ...mentionedSkills].some(name => name.toLowerCase() === tag.toLowerCase())
    if (!seen) mentionedSkills.push(tag)
  }
  const location = [field('CITY'), field('COUNTRY')].filter(Boolean).join(', ')
  const totalYears = experience.reduce((sum, item) => sum + (item.years || 0), 0)

  return {
    name, headline, summary, location, contacts, mentionedSkills,
    photo: photoRow ? 'data:image/jpeg;base64,' + photoRow.imageBase64 : photoUrl,
    experience, education, projects, languages, skills, other, sections, groupDetails,
    stats: { experience: experience.length, projects: projects.length, skills: skills.length, languages: languages.length,
      years: totalYears ? Math.round(totalYears * 10) / 10 : null },
    empty: !name && !contacts.length && !experience.length && !education.length && !projects.length
      && !languages.length && !skills.length && !other.length && !sections.length && !summary,
  }
}

const OTHER_CODES = { Interests: 'INTEREST', Volunteering: 'VOLUNTEERING', Certifications: 'CERTIFICATION', Awards: 'AWARD', Other: 'OTHER' }
const demoValue = field => clean(field?.value)

/** Convert the in-memory demo review draft into the connected shape used by the profile. */
export function demoProfileFacts(draft) {
  if (!draft) return { professional: {}, photoUrl: '' }
  const p = draft.professional || {}, profile = draft.profile || {}
  const items = group => group?.items || []
  const person = items(profile.personal)[0] || {}
  const personal = [['FULL_NAME', 'fullName'], ['EMAIL', 'email'], ['PHONE', 'phone'], ['CITY', 'city']]
    .map(([fieldCode, key]) => ({ fieldCode, value: demoValue(person[key]) })).filter(row => row.value)
  return {
    photoUrl: demoValue(person.photo),
    professional: {
      personal,
      skills: items(p.skills).map(item => ({ skillCode: demoValue(item.name), evidence: { source: item.name?.status } })).filter(row => row.skillCode),
      experience: items(p.experience).map(item => ({ roleFamilyCode: demoValue(item.role), details: demoValue(item.summary),
        reviewedRelevantYears: Number(item.months?.value) > 0 ? Math.round(Number(item.months.value) / 1.2) / 10 : null })),
      education: items(p.education).map(item => ({ degreeLevelCode: demoValue(item.degree), subjectCode: demoValue(item.subject) })),
      languages: items(p.languages).map(item => ({ languageCode: demoValue(item.name), levelCode: demoValue(item.level) })),
      projects: items(p.projects).map(item => ({ projectId: demoValue(item.title), details: demoValue(item.summary) })),
      other: [
        ...items(profile.other).map(item => ({ categoryCode: OTHER_CODES[demoValue(item.category)] || 'OTHER', value: demoValue(item.summary) })),
        ...(draft.supplements || []),
      ],
    },
  }
}
