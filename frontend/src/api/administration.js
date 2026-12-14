// Account management uses the independent Java identity API.
import { pageItems, pageRequest, resourceId as id } from './page-request.js'
const accounts = '/api/v1/admin/users'
const user = value => `${accounts}/${id(value)}`
export const users = filters => pageItems(accounts, filters)
export const userDetail = value => pageRequest(user(value))
export const createUser = ({ username, email, roles }) => pageRequest(accounts, 'post', { username, email, roles })
export const saveUser = ({ userId, email, revision }) => pageRequest(user(userId), 'put', { email, revision })
export const changeUserStatus = (value, status, revision) => pageRequest(`${user(value)}/status`, 'put', { status, revision })
export const assignRole = (value, revision, roles) => pageRequest(`${user(value)}/roles`, 'put', { roles, revision })
export const roles = () => pageRequest('/api/v1/admin/roles')
const rolePath = value => `/api/v1/admin/roles/${id(value)}/permissions`
export const readRolePermissions = value => pageRequest(rolePath(value))
export const rolePermissions = ({ roleCode, permissions, revision }) =>
  pageRequest(rolePath(roleCode), 'put', { permissions, revision })
export const permissions = () => pageRequest('/api/v1/admin/permissions')
