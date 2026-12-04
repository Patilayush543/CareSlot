export async function requestJson(url, options = {}) {
  const response = await fetch(url, options);
  let data;
  try {
    data = await response.json();
  } catch (_) {
    data = {};
  }
  if (!response.ok) {
    throw new Error(data?.error || data?.message || `Request failed (${response.status}).`);
  }
  return data;
}

export function listFromResponse(data, keys = []) {
  if (Array.isArray(data)) return data;
  for (const key of keys) {
    if (Array.isArray(data?.[key])) return data[key];
  }
  return [];
}

export function authHeaders(token) {
  return token ? { Authorization: `Bearer ${token}` } : {};
}
