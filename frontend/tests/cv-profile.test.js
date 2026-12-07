import { test } from 'node:test'
import assert from 'node:assert/strict'
import { buildCvProfile, demoProfileFacts, formatPeriod } from '../src/utils/cv-profile.js'
import { makeSection, makeSkill } from '../src/utils/cv-supplements.js'
import { createReviewDraft } from '../src/mock/review-draft.js'

const extracted = text => ({ text, page: 1, source: 'EXTRACTED' })
const facts = () => ({
  personal: [
    { fieldCode: 'FULL_NAME', value: 'Sample Candidate', evidence: extracted('') },
    { fieldCode: 'GENDER', value: 'Not stated', evidence: extracted('') },
    { fieldCode: 'PHONE', value: '+33 6 00 00 00 00', evidence: extracted('') },
    { fieldCode: 'EMAIL', value: 'candidate@example.test', evidence: extracted('') },
    { fieldCode: 'LINKEDIN', value: 'linkedin.com/in/sample', evidence: extracted('') },
    { fieldCode: 'PHOTO', value: 'YES', imageBase64: 'AAAA', evidence: extracted('') },
  ],
  skills: [{ skillCode: 'JAVA', evidence: extracted('Java') }, { skillCode: 'SQL', evidence: extracted('SQL') }],
  experience: [
    { roleFamilyCode: 'DATA_ANALYST', startMonth: '2021-01', endMonth: '2022-06', isCurrent: false, supportedSkillCodes: ['SQL'], reviewedRelevantYears: 1.5, evidence: extracted('Built reports\nAutomated checks') },
    { roleFamilyCode: 'SOFTWARE_ENGINEER', startMonth: '2023-02', endMonth: null, isCurrent: true, supportedSkillCodes: ['JAVA'], reviewedRelevantYears: 2, evidence: extracted('') },
  ],
  education: [{ degreeLevelCode: 'BACHELOR', subjectCode: 'COMPUTER_SCIENCE', evidence: extracted('') }, { degreeLevelCode: 'MASTER', subjectCode: 'ENGINEERING', evidence: extracted('') }],
  languages: [{ languageCode: 'ENGLISH', levelCode: 'C1', evidence: extracted('') }],
  projects: [{ projectId: 'RECRUITMENT_PORTAL', supportedSkillCodes: ['JAVA'], supportedConditionCodes: [], evidence: extracted('Vue interface') }],
  other: [
    { categoryCode: 'INTEREST', value: 'Chess', evidence: extracted('Chess') },
    makeSkill('Figma'), makeSection('Certificates', 'Cloud practitioner'), makeSection('Experience', 'Freelance work'),
  ],
})

test('profile shows contacts without gender and orders current experience and highest degree first', () => {
  const profile = buildCvProfile(facts())
  assert.equal(profile.name, 'Sample Candidate')
  assert.equal(profile.photo, 'data:image/jpeg;base64,AAAA')
  assert.deepEqual(profile.contacts.map(item => item.code), ['EMAIL', 'PHONE', 'LINKEDIN'])
  assert.equal(profile.contacts[0].href, 'mailto:candidate@example.test')
  assert.equal(profile.contacts[1].href, 'tel:+33600000000')
  assert.equal(profile.contacts[2].href, 'https://linkedin.com/in/sample')
  assert.equal(profile.headline, 'Software Engineer')
  assert.deepEqual(profile.experience.map(item => item.title), ['Software Engineer', 'Data Analyst'])
  assert.deepEqual(profile.education.map(item => item.title), ['Master', 'Bachelor'])
  assert.deepEqual(profile.skills, ['Java', 'SQL', 'Figma'])
  assert.deepEqual(profile.other, [{ label: 'Interests and hobbies', items: ['Chess'] }])
  assert.deepEqual(profile.sections, [{ name: 'Certificates', text: 'Cloud practitioner' }])
  assert.equal(profile.groupDetails.experience, 'Freelance work')
  assert.equal(profile.stats.years, 3.5)
  assert.equal(profile.empty, false)
})

test('profile building never mutates the reviewed facts and handles empty input', () => {
  const before = facts(), copy = JSON.parse(JSON.stringify(before))
  buildCvProfile(before)
  assert.deepEqual(before, copy)
  assert.equal(buildCvProfile({}).empty, true)
  assert.equal(buildCvProfile(undefined).empty, true)
})

test('unsafe contact values are shown as text, not links', () => {
  const profile = buildCvProfile({ personal: [{ fieldCode: 'WEBSITE', value: 'javascript:alert(1)' }, { fieldCode: 'EMAIL', value: 'not an email' }] })
  assert.ok(profile.contacts.every(item => item.href === ''))
})

test('periods format months and current roles', () => {
  assert.equal(formatPeriod('2023-02', null, true, 'en-GB', 'Present'), 'Feb 2023 – Present')
  assert.equal(formatPeriod('2021-01', '2022-06', false, 'en-GB'), 'Jan 2021 – Jun 2022')
  assert.equal(formatPeriod('', '', false), '')
})

test('demo drafts convert into a complete profile', () => {
  const { professional, photoUrl } = demoProfileFacts(createReviewDraft())
  const profile = buildCvProfile(professional, { photoUrl })
  assert.equal(profile.name, 'Alex Martin')
  assert.ok(profile.photo.startsWith('data:image/svg+xml'))
  assert.deepEqual(profile.skills, ['Java', 'Vue', 'SQL'])
  assert.equal(profile.experience[0].title, 'Software Engineer')
  assert.equal(profile.projects[0].details, 'Built a Vue interface for recruitment workflows.')
  assert.ok(!profile.contacts.some(item => item.code === 'GENDER'))
  assert.equal(buildCvProfile(demoProfileFacts(createReviewDraft('empty')).professional).empty, true)
})

test('summary sections, location and evidence-only skills are surfaced separately', () => {
  const input = facts()
  input.personal.push({ fieldCode: 'CITY', value: 'Vanves' }, { fieldCode: 'COUNTRY', value: 'France' })
  input.experience[0].supportedSkillCodes.push('POWER_BI')
  input.other.push(makeSection('Professional summary', 'Engineering student.'))
  const profile = buildCvProfile(input)
  assert.equal(profile.summary, 'Engineering student.')
  assert.equal(profile.location, 'Vanves, France')
  assert.deepEqual(profile.mentionedSkills, ['Power BI'])
  assert.ok(!profile.sections.some(section => section.name === 'Professional summary'))
})
