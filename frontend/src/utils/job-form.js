export const criteria = ['Skills', 'Experience', 'Education', 'Languages', 'Projects']

export function createJobForm() {
  return {
    title: '', description: '', location: '', requirements: [],
    activeCriteria: [...criteria], percentages: ['20', '20', '20', '20', '20'],
  }
}

export function weightUnits(value) {
  const text = String(value).trim()
  // Five percentage decimals represent seven fractional decimal places exactly.
  if (!/^\d+(\.\d{1,5})?$/.test(text)) return null
  const [whole, fraction = ''] = text.split('.')
  const units = Number(whole) * 100000 + Number(fraction.padEnd(5, '0'))
  return Number.isSafeInteger(units) && units <= 10000000 ? units : null
}

export function validateWeights(form) {
  const errors = []
  const units = form.percentages.map(weightUnits)
  if (!form.activeCriteria.length) errors.push('Select at least one active assessment category.')
  if (units.some((value) => value === null)) errors.push('Weights must be from 0 to 100 with at most five percentage decimals.')
  else {
    if (units.reduce((sum, value) => sum + value, 0) !== 10000000) errors.push('Weight percentages must total exactly 100%. Values are not normalized automatically.')
    criteria.forEach((category, index) => {
      if (!form.activeCriteria.includes(category) && units[index] !== 0) errors.push(`${category}: an inactive category must have zero weight.`)
    })
  }
  return errors
}
