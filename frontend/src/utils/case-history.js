const statusLabels = {
  AWAITING_UPLOAD: 'Awaiting upload', UPLOADED: 'Uploading', EXTRACTING: 'Extracting',
  REVIEW_REQUIRED: 'Review required', CONFIRMED: 'Ready to run',
  AUTOMATED_RUNNING: 'Running', AUTOMATED_COMPLETE: 'Complete',
  FAILED_RETRYABLE: 'Failed (retryable)', FAILED_FINAL: 'Failed',
}

export function getCaseDestination(entry) {
  const params = { caseId: entry.caseId }
  if (['AWAITING_UPLOAD', 'UPLOADED', 'EXTRACTING'].includes(entry.processingStatus)) {
    return { name: 'CvUpload', params }
  }
  if (entry.processingStatus === 'REVIEW_REQUIRED') return { name: 'CvReview', params }
  if (['CONFIRMED', 'AUTOMATED_RUNNING'].includes(entry.processingStatus)) {
    return { name: 'SimulationProgress', params }
  }
  if (entry.processingStatus === 'AUTOMATED_COMPLETE') return { name: 'SimulationResults', params }
  if (['FAILED_RETRYABLE', 'FAILED_FINAL'].includes(entry.processingStatus)) {
    return { name: entry.confirmedAt ? 'SimulationProgress' : 'CvUpload', params }
  }
  return null
}

export function selectCaseSummary(entry) {
  const complete = entry.processingStatus === 'AUTOMATED_COMPLETE'
  const score = complete ? entry.resultSummary?.objective : null
  // List rows contain public summaries only, never drafts, evidence or private parameters.
  return {
    caseId: entry.caseId, jobTitle: entry.jobTitle, version: entry.version,
    createdAt: entry.createdAt || null, uploadedAt: entry.uploadedAt || null,
    expiresAt: entry.expiresAt, status: statusLabels[entry.processingStatus] || 'Unavailable',
    statusType: entry.processingStatus.startsWith('FAILED') ? 'danger' : complete ? 'success' : 'info',
    score: Number.isFinite(score) && score >= 0 && score <= 100 ? score : null,
    destination: getCaseDestination(entry),
    actionLabel: complete ? 'View Results' : 'Continue',
  }
}

export function sortCaseSummaries(rows) {
  const timestamp = (entry) => Date.parse(entry.uploadedAt || entry.createdAt) || 0
  return [...rows].sort((a, b) => timestamp(b) - timestamp(a)
    || b.caseId.localeCompare(a.caseId, 'en', { numeric: true }))
}
