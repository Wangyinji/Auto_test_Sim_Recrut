<script setup>
import { t, useLocalizedValidation } from '../../i18n/index.js'
import { computed, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElCheckbox, ElDialog, ElForm, ElFormItem, ElInput } from 'element-plus'
import AuthLayout from '../../layouts/AuthLayout.vue'
import FieldIcon from '../../components/simrecrut/FieldIcon.vue'
import PasswordInput from '../../components/simrecrut/PasswordInput.vue'
import { sendRegistrationCode, register } from '../../api/login.js'
import { authPageRoute, resolvedAuthReturnPath } from '../../utils/auth-navigation.js'
import {
  validateUsername, validateEmail, validateNewPassword, validatePasswordConfirmation, validateAgreement,
} from '../../utils/registration-validation.js'

const router = useRouter()
const route = useRoute()
const returnTo = computed(() => resolvedAuthReturnPath(route.query.redirect, path => router.resolve(path)))
const formRef = ref()
const form = reactive({ username: '', email: '', password: '', confirmation: '', emailCode: '', agreedToTerms: false })
const loading = ref(false)
const registrationError = ref('')
const createdUsername = ref('')
const notice = ref('')
const sendingCode = ref(false)
const codeNotice = ref('')
const challenge = ref(null)
const now = ref(Date.now())
const resendAt = ref(0)
const normalizedEmail = computed(() => form.email.trim().toLowerCase())
const cooldown = computed(() => Math.max(0, Math.ceil((resendAt.value - now.value) / 1000)))
const challengeValid = computed(() => challenge.value?.email === normalizedEmail.value
  && challenge.value.expiresAt > now.value)
const timer = setInterval(() => { now.value = Date.now() }, 1000)
onUnmounted(() => clearInterval(timer))
watch(normalizedEmail, () => {
  challenge.value = null
  form.emailCode = ''
  codeNotice.value = ''
})
async function requestCode() {
  if (sendingCode.value || cooldown.value || loading.value) return
  if (!await formRef.value.validateField('email').then(() => true).catch(() => false)) return
  if (sendingCode.value || cooldown.value || loading.value) return
  sendingCode.value = true
  registrationError.value = ''
  const email = normalizedEmail.value
  try {
    const { data } = await sendRegistrationCode({ email })
    const receivedAt = Date.now()
    now.value = receivedAt
    resendAt.value = receivedAt + data.resendAfterSeconds * 1000
    if (email !== normalizedEmail.value) return
    challenge.value = { id: data.challengeId, email,
      expiresAt: receivedAt + data.expiresInSeconds * 1000 }
    form.emailCode = ''
    codeNotice.value = 'Code sent. Check your inbox and spam folder.'
  } catch (error) {
    const retryAfter = Number(error.response?.headers?.['retry-after'])
    if (retryAfter > 0) resendAt.value = Date.now() + retryAfter * 1000
    registrationError.value = error.message || 'Unable to send a verification code. Please retry.'
  } finally { sendingCode.value = false }
}
const rules = {
  username: [{ validator: validateUsername, trigger: 'blur' }],
  email: [{ validator: validateEmail, trigger: 'blur' }],
  password: [{ validator: validateNewPassword, trigger: 'blur' }],
  confirmation: [{
    validator: (_rule, value, callback) => {
      const error = validatePasswordConfirmation(form.password, value)
      callback(error ? new Error(error) : undefined)
    },
    trigger: 'blur',
  }],
  emailCode: [{ validator: (_rule, value, callback) => {
    callback(challengeValid.value && /^[0-9]{6}$/.test(value) ? undefined
      : new Error(t('Request a code for this email and enter its six digits before it expires.')))
  }, trigger: 'blur' }],
  agreedToTerms: [{ validator: validateAgreement, trigger: 'change' }],
}

function passwordChanged() {
  registrationError.value = ''
  if (form.confirmation) formRef.value.validateField('confirmation').catch(() => {})
}

async function submitRegistration() {
  if (loading.value || sendingCode.value || createdUsername.value) return
  registrationError.value = ''
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid || loading.value || sendingCode.value) return
  loading.value = true
  try {
    const { data } = await register({ username: form.username.trim(), email: normalizedEmail.value,
      password: form.password, passwordConfirmation: form.confirmation,
      accountType: 'CANDIDATE', challengeId: challenge.value.id,
      emailCode: form.emailCode, agreedToTerms: form.agreedToTerms })
    createdUsername.value = data.username
    challenge.value = null
    form.emailCode = ''
    form.password = ''
    form.confirmation = ''
  } catch (error) {
    // Verification is consumed before account creation, including duplicate-account failures.
    challenge.value = null
    form.emailCode = ''
    codeNotice.value = ''
    registrationError.value = error.message || 'Unable to create your account. Please try again.'
  } finally {
    loading.value = false
  }
}

function goToLogin() {
  router.push(authPageRoute('Login', returnTo.value))
}

useLocalizedValidation(formRef)
</script>

<template>
  <AuthLayout title-id="register-title">
    <div v-if="createdUsername" class="result-state" role="status">
      <div class="result-icon success" aria-hidden="true">✓</div>
      <h1 id="register-title">{{ $t("Account created successfully") }}</h1>
      <p>{{ $t('Your {role} account {name} is ready.', { role: $t('Candidate'), name: createdUsername }) }}</p>
      <p>{{ $t("You can now sign in with your username or email.") }}</p>
      <p v-if="returnTo" class="result-note">{{ $t('Sign in to return to your selected page. No simulation has been created.') }}</p>
      <p v-else class="result-note">{{ $t("Your account is saved. Sign in to continue to your workspace.") }}</p>
      <ElButton type="primary" size="large" @click="goToLogin">{{ $t("Go to sign in") }}</ElButton>
    </div>

    <template v-else>
      <h1 id="register-title">{{ $t("Create an account") }}</h1>
      <p class="register-subtitle">{{ $t("Join SimRecrut and start your simulation journey") }}</p>
      <p v-if="returnTo" class="result-note">{{ $t('Your selected page is kept while you create an account. You will sign in afterwards to continue.') }}</p>
      <div class="feedback" aria-live="polite" aria-atomic="true">
        <ElAlert v-if="registrationError" :title="$t(registrationError)" type="error"
          show-icon :closable="false" />
      </div>

      <ElForm ref="formRef" :model="form" :rules="rules" label-position="top"
        :disabled="loading" :aria-busy="loading || sendingCode" @submit.prevent="submitRegistration">
        <ElFormItem :label="$t(&quot;Username&quot;)" prop="username">
          <ElInput v-model="form.username" :placeholder="$t(&quot;Enter a username&quot;)" size="large"
            autocomplete="username" autocapitalize="none" :spellcheck="false"
            aria-describedby="username-hint" @input="registrationError = ''">
            <template #prefix><FieldIcon name="user" /></template>
          </ElInput>
        </ElFormItem>
        <p id="username-hint" class="field-hint">{{ $t("3-20 characters: letters, numbers or underscores.") }}</p>

        <ElFormItem :label="$t(&quot;Email address&quot;)" prop="email">
          <ElInput v-model="form.email" :placeholder="$t(&quot;Enter your email address&quot;)" size="large"
            autocomplete="email" inputmode="email" autocapitalize="none" :spellcheck="false"
            @input="registrationError = ''">
            <template #prefix><FieldIcon name="email" /></template>
          </ElInput>
        </ElFormItem>

        <ElFormItem :label="$t(&quot;Email verification code&quot;)" prop="emailCode">
          <div class="code-row">
            <ElInput v-model="form.emailCode" :placeholder="$t(&quot;6-digit code&quot;)" size="large"
              inputmode="numeric" autocomplete="one-time-code" maxlength="6" />
            <ElButton :loading="sendingCode" :disabled="loading || sendingCode || cooldown > 0"
              @click="requestCode">{{ cooldown ? $t('Resend in {seconds}s', { seconds: cooldown }) : $t('Send code') }}</ElButton>
          </div>
        </ElFormItem>
        <p v-if="sendingCode" class="field-hint" role="status">{{ $t("Sending your code. This may take a few seconds.") }}</p>
        <p v-else-if="codeNotice" class="field-hint" role="status">{{ $t(codeNotice) }}
          {{ $t(challenge && !challengeValid ? 'Code expired. Request a new code.' : '') }}</p>

        <ElFormItem :label="$t(&quot;Password&quot;)" prop="password">
          <PasswordInput v-model="form.password" :placeholder="$t(&quot;Create a password&quot;)" :disabled="loading"
            aria-describedby="password-hint" @input="passwordChanged" />
        </ElFormItem>
        <p id="password-hint" class="field-hint">{{ $t('Use at least 12 characters.') }}</p>

        <ElFormItem :label="$t(&quot;Confirm password&quot;)" prop="confirmation">
          <PasswordInput v-model="form.confirmation" :placeholder="$t(&quot;Confirm your password&quot;)"
            :disabled="loading" @input="registrationError = ''" />
        </ElFormItem>

        <ElFormItem prop="agreedToTerms" class="agreement-item">
          <div class="agreement-row">
            <ElCheckbox v-model="form.agreedToTerms" :aria-label="$t(&quot;Read registration and privacy notices&quot;)"> {{ $t("I have read the") }} </ElCheckbox>
            <button type="button" class="notice-link" :disabled="loading" @click="notice = 'terms'"> {{ $t("Terms of Use") }} </button>
            <span>{{ $t("and") }}</span>
            <button type="button" class="notice-link" :disabled="loading" @click="notice = 'privacy'"> {{ $t("Privacy Policy") }} </button>
          </div>
        </ElFormItem>

        <ElButton class="full-width" type="primary" size="large" native-type="submit"
          :loading="loading" :disabled="loading || sendingCode">
          {{ $t(loading ? 'Creating account...' : 'Create account') }}
        </ElButton>
      </ElForm>

      <div class="sign-in-divider"><span>{{ $t("Already have an account?") }}</span></div>
      <ElButton class="full-width" size="large" :disabled="loading" @click="goToLogin">{{ $t("Sign in") }}</ElButton>
    </template>

    <ElDialog :model-value="Boolean(notice)" :title="$t(notice === 'terms' ? 'Registration notice' : 'Privacy notice')"
      width="min(480px, calc(100vw - 32px))" @close="notice = ''">
      <p v-if="notice === 'terms'">{{ $t("This service creates a Candidate account for the SimRecrut course project. This notice is not a finalized legal agreement.") }}</p>
      <template v-else>
        <p>{{ $t("Your username, email and hashed password are stored in the configured project database. Your password is used for authentication and is not stored as readable text.") }}</p>
        <p>{{ $t("A verification code is sent to confirm your email address. You can optionally remember your username or email in this browser; this option never saves your password.") }}</p>
      </template>
      <template #footer><ElButton type="primary" @click="notice = ''">{{ $t("Close") }}</ElButton></template>
    </ElDialog>
  </AuthLayout>
</template>

<style scoped>
h1 { margin: 0; font-size: 27px; letter-spacing: -0.7px; color: var(--sr-ink); }
.register-subtitle { margin: 8px 0 24px; font-size: 14px; line-height: 1.5; color: var(--sr-text-muted); }
.feedback:has(.el-alert) { margin-bottom: 20px; }
:deep(.el-form-item) { margin-bottom: 23px; }
:deep(.el-form-item__label) { color: var(--sr-text); font-weight: 600; padding-bottom: 7px; }
:deep(.el-input__wrapper) { padding: 3px 12px; }
:deep(.el-input__prefix-inner) { margin-right: 4px; }
:deep(.el-form-item__error) { position: static; width: 100%; padding-top: 6px; }
.field-hint { margin: -16px 0 17px; color: var(--sr-text-muted); font-size: 12px; line-height: 1.5; }
.agreement-row { display: flex; flex-wrap: wrap; align-items: center; gap: 0 5px; font-size: 12px; }
:deep(.el-checkbox__label) { color: var(--sr-text-secondary); font-size: 12px; }
.notice-link { padding: 0; border: 0; background: transparent; color: var(--sr-primary); font: inherit; cursor: pointer; }
.notice-link:focus-visible { outline: 2px solid var(--sr-primary); outline-offset: 2px; }
.notice-link:disabled { cursor: default; color: var(--sr-text-subtle); }
.code-row { display: flex; align-items: center; gap: 8px; width: 100%; }
.code-row .el-input { flex: 1; min-width: 0; }
.code-row .el-button { margin: 0; }
.full-width { width: 100%; font-weight: 600; }
.sign-in-divider { display: flex; align-items: center; gap: 10px; margin: 20px 0 16px; color: var(--sr-text-muted); font-size: 12px; }
.sign-in-divider::before, .sign-in-divider::after { content: ''; height: 1px; flex: 1; background: var(--sr-border); }
.result-state { text-align: center; padding: 24px 0; }
.result-state p { color: var(--sr-text-muted); line-height: 1.7; font-size: 14px; overflow-wrap: anywhere; }
.result-state h1 { font-size: 25px; }
.result-icon { display: grid; place-items: center; width: 64px; height: 64px; margin: 0 auto 24px; border-radius: 50%; font-size: 38px; }
.success { background: #e5f7ec; color: #20854b; }
.result-note { margin-top: 24px; }
.result-state .el-button { width: 100%; margin-top: 16px; }
:deep(.el-dialog__body p) { line-height: 1.7; }
</style>
