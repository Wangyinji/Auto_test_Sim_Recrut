import test from 'node:test'
import assert from 'node:assert/strict'
import { PDFDocument, PDFName } from 'pdf-lib'
import { validateCvFile, maximumCvBytes } from '../src/utils/cv-validation.js'

async function pdfFile(pages = 1, encrypted = false) {
  const document = await PDFDocument.create()
  for (let page = 0; page < pages; page += 1) document.addPage()
  if (encrypted) {
    // Encryption is rejected on the trailer flag, before any encrypted content is read.
    document.context.trailerInfo.Encrypt = document.context.register(document.context.obj({
      Filter: PDFName.of('Standard'), V: 1, R: 2, P: -4,
    }))
  }
  return new File([await document.save({ addDefaultPage: false })], 'sample-cv.pdf', { type: 'application/pdf' })
}

test('PDF validation reads compressed page trees and enforces the 20-page limit', async () => {
  assert.equal((await validateCvFile(await pdfFile(20))).pageCount, 20)
  await assert.rejects(validateCvFile(await pdfFile(21)), /no more than 20 pages/)
  await assert.rejects(validateCvFile(await pdfFile(0)), /at least one page/)
})

test('PDF validation rejects wrong formats, oversized, empty, corrupt and encrypted files', async () => {
  await assert.rejects(validateCvFile(new File(['image'], 'cv.png', { type: 'image/png' })), /Choose one PDF/)
  await assert.rejects(validateCvFile(new File([], 'cv.pdf')), /empty/)
  await assert.rejects(validateCvFile({ name: 'cv.pdf', type: 'application/pdf', size: maximumCvBytes + 1 }), /10 MB or smaller/)
  await assert.rejects(validateCvFile(new File(['not a PDF'], 'cv.pdf', { type: 'application/pdf' })), /valid PDF/)
  await assert.rejects(validateCvFile(await pdfFile(1, true)), /Encrypted or password-protected/)
})
