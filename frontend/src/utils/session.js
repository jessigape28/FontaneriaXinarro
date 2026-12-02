import api from '../api/api';
import { useAuthStore } from '../store/authStore';
import { useDashboardStore } from '../store/dashboardStore';

// "María García" → "MG"; con una sola palabra, su inicial.
export const initialsOf = (fullName) =>
    (fullName ?? '')
        .split(/\s+/)
        .filter(Boolean)
        .slice(0, 2)
        .map((word) => word[0].toUpperCase())
        .join('');

// Cierra la sesión en el servidor (borra la cookie) y limpia lo que había en memoria.
export const logout = () =>
    api.post('/auth/logout').finally(() => {
        useDashboardStore.getState().clear();
        useAuthStore.getState().clearUser();
    });
