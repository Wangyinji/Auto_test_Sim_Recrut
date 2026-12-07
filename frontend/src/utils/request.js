import { t, language, languageOptions } from '../i18n/index.js'
/** Authenticated JSON transport using the RuoYi-Vue3 interceptor convention. */
import axios from "axios";
import { ElMessage } from "element-plus";
import { getToken, removeToken } from "./auth";
import { requestErrorMessage } from "./ui-message.js";
import { expiredSessionLoginUrl } from './auth-navigation.js';

const request = axios.create({
  baseURL: import.meta.env.VITE_APP_BASE_API || "/dev-api",
  timeout: 15000,
});
function expireSession(config) {
  // An old in-flight request must not revoke a subsequent sign-in.
  if (config?.publicRequest || config?.sessionToken !== getToken()) return;
  removeToken();
  if (location.pathname !== "/login") location.assign(expiredSessionLoginUrl(location));
}
request.interceptors.request.use((config) => {
  config.publicRequest = config.headers.isToken === false;
  config.headers["Accept-Language"] = languageOptions.find(option => option.value === language.value).lang;
  const token = config.publicRequest ? undefined : getToken();
  config.sessionToken = token;
  if (token) config.headers.Authorization = `Bearer ${token}`;
  delete config.headers.isToken;
  return config;
});
request.interceptors.response.use(
  (response) => {
    const body = response.data;
    const code = body.code ?? 200;
    if (code === 0 || code === 200) return body;
    if (code === 401) expireSession(response.config);
    const message = requestErrorMessage({ response: { status: code, data: body } });
    if (!response.config.silent) ElMessage.error(t(message));
    return Promise.reject(Object.assign(new Error(message), {
      config: response.config,
      response: { ...response, status: code },
    }));
  },
  (error) => {
    if (axios.isCancel(error)) return Promise.reject(error);
    if (error.response?.status === 401) expireSession(error.config);
    error.message = requestErrorMessage(error);
    if (!error.config?.silent) ElMessage.error(t(error.message));
    return Promise.reject(error);
  },
);
export default request;
