import apiClient from './apiClient';

export async function getDashboardStats() {
  const response = await apiClient.get('/api/dashboard/stats');
  return response.data;
}

export async function listJobs({ search = '', jobType = '', paused = '', page = 0, size = 10 } = {}) {
  const params = { page, size };
  if (search && search.trim()) params.search = search.trim();
  if (jobType) params.jobType = jobType;
  if (paused !== '' && paused !== null && paused !== undefined) params.paused = paused;
  const response = await apiClient.get('/api/jobs', { params });
  return response.data;
}

export async function getJob(jobId) {
  const response = await apiClient.get(`/api/jobs/${jobId}`);
  return response.data;
}

export async function getEmailPolicy() {
  const response = await apiClient.get('/api/jobs/email-policy');
  return response.data;
}

export async function createJob(payload) {
  const response = await apiClient.post('/api/jobs', payload);
  return response.data;
}

export async function updateJobSchedule(jobId, payload) {
  const response = await apiClient.put(`/api/jobs/${jobId}/schedule`, payload);
  return response.data;
}

export async function runJobNow(jobId) {
  const response = await apiClient.post(`/api/jobs/${jobId}/run-now`);
  return response.data;
}

export async function pauseJob(jobId) {
  const response = await apiClient.post(`/api/jobs/${jobId}/pause`);
  return response.data;
}

export async function resumeJob(jobId) {
  const response = await apiClient.post(`/api/jobs/${jobId}/resume`);
  return response.data;
}

export async function getJobExecutions(jobId, { status = '', page = 0, size = 10 } = {}) {
  const params = { page, size };
  if (status) params.status = status;
  const response = await apiClient.get(`/api/jobs/${jobId}/executions`, { params });
  return response.data;
}

export async function listExecutions({ status = '', jobId = null, page = 0, size = 20 } = {}) {
  const params = { page, size };
  if (status) params.status = status;
  if (jobId) params.jobId = jobId;
  const response = await apiClient.get('/api/executions', { params });
  return response.data;
}

export async function listDeadLetterExecutions({ jobId = null, page = 0, size = 15 } = {}) {
  const params = { page, size };
  if (jobId) params.jobId = jobId;
  const response = await apiClient.get('/api/executions/dead-letter', { params });
  return response.data;
}

export async function getExecution(executionId) {
  const response = await apiClient.get(`/api/executions/${executionId}`);
  return response.data;
}

export async function getExecutionAttempts(executionId) {
  const response = await apiClient.get(`/api/executions/${executionId}/attempts`);
  return response.data;
}

export async function cancelExecution(executionId) {
  const response = await apiClient.post(`/api/executions/${executionId}/cancel`);
  return response.data;
}

export async function retryExecution(executionId) {
  const response = await apiClient.post(`/api/executions/${executionId}/retry`);
  return response.data;
}

export async function getExecutionArtifacts(executionId) {
  const response = await apiClient.get(`/api/executions/${executionId}/artifacts`);
  return response.data;
}

export async function previewArtifact(artifactId) {
  const response = await apiClient.get(`/api/artifacts/${artifactId}/preview`);
  return response.data;
}

export async function downloadArtifactCsv(artifactId, fallbackFileName = 'report.csv') {
  const response = await apiClient.get(`/api/artifacts/${artifactId}/download`, {
    responseType: 'blob',
  });
  const disposition = response.headers?.['content-disposition'] || '';
  const fileNameMatch = disposition.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i);
  const fileName = fileNameMatch ? decodeURIComponent(fileNameMatch[1]) : fallbackFileName;

  const url = window.URL.createObjectURL(new Blob([response.data], { type: 'text/csv;charset=utf-8;' }));
  const link = document.createElement('a');
  link.href = url;
  link.setAttribute('download', fileName);
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.URL.revokeObjectURL(url);
}

export async function listWorkers() {
  const response = await apiClient.get('/api/workers');
  return response.data;
}
