import api from './client.js';

/**
 * Every call of the Stage 5 API in one place.
 * Each returns the envelope { success, message, data }: use .data for the payload.
 */
export const auth = {
  csrf: () => api.get('/auth/csrf'),                                   // writes the XSRF-TOKEN cookie
  login: (email, password) => api.post('/auth/login', { email, password }),
  register: (body) => api.post('/auth/register', body),               // { name, email, password }
  logout: () => api.post('/auth/logout'),
  me: () => api.get('/users/me'),
};

export const requests = {
  // filters: status, priority, category, createdByUserId, assignedReviewerId, page, size
  search: (params) => api.get('/requests', { params }),
  byUser: (userId, params) => api.get(`/requests/by-user/${userId}`, { params }),
  get: (id) => api.get(`/requests/${id}`),
  create: (body) => api.post('/requests', body),                      // { title, description, category, priority }
  update: (id, body) => api.put(`/requests/${id}`, body),             // DRAFT only
  remove: (id) => api.delete(`/requests/${id}`),                      // soft delete, DRAFT only
  submit: (id) => api.post(`/requests/${id}/submit`),
  approve: (id, reason) => api.post(`/requests/${id}/approve`, { reason: reason || null }),
  reject: (id, reason) => api.post(`/requests/${id}/reject`, { reason: reason || null }),
  escalate: (id) => api.post(`/requests/${id}/escalate`),
  assign: (id, reviewerId) => api.patch(`/requests/${id}/assign/${reviewerId}`),
  close: (id) => api.post(`/requests/${id}/close`),
  archive: (id) => api.post(`/requests/${id}/archive`),
};

export const users = {
  list: (params) => api.get('/users', { params }),                    // ADMIN: page, size
  get: (id) => api.get(`/users/${id}`),
  update: (id, body) => api.put(`/users/${id}`, body),                // { name, email }
  setActive: (id, active) => api.patch(`/users/${id}/active`, { active }),
};
