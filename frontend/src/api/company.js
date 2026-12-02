import api from './api';

export const getCompany = () => api.get('/company').then((response) => response.data);

export const saveCompany = (company) => api.put('/company', company).then((response) => response.data);

// La imagen se pide como archivo (blob), con la cookie de sesión como el resto de peticiones.
export const getCompanyLogo = () =>
    api.get('/company/logo', { responseType: 'blob' }).then((response) => response.data);

export const uploadCompanyLogo = (file) => {
    const data = new FormData();
    data.append('file', file);

    return api.put('/company/logo', data);
};

export const deleteCompanyLogo = () => api.delete('/company/logo');
