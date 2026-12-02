import api from './api';

export const getDashboard = () => api.get('/dashboard').then((response) => response.data);
