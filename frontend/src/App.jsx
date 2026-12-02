import { useEffect } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import api from './api/api';
import { useAuthStore } from './store/authStore';
import ProtectedRoute from './components/ProtectedRoute';
import AppLayout from './components/AppLayout';
import LoginPage from './pages/LoginPage';
import HomePage from './pages/HomePage';
import CustomersPage from './pages/CustomersPage';
import CustomerFormPage from './pages/CustomerFormPage';
import ItemsPage from './pages/ItemsPage';
import ItemFormPage from './pages/ItemFormPage';
import SuppliersPage from './pages/SuppliersPage';
import SupplierFormPage from './pages/SupplierFormPage';
import PropertyAdministratorsPage from './pages/PropertyAdministratorsPage';
import PropertyAdministratorFormPage from './pages/PropertyAdministratorFormPage';
import SalesInvoicesPage from './pages/SalesInvoicesPage';
import SalesInvoiceDetailPage from './pages/SalesInvoiceDetailPage';
import SalesInvoiceFormPage from './pages/SalesInvoiceFormPage';
import PurchaseInvoicesPage from './pages/PurchaseInvoicesPage';
import PurchaseInvoiceDetailPage from './pages/PurchaseInvoiceDetailPage';
import PurchaseInvoiceFormPage from './pages/PurchaseInvoiceFormPage';
import ReportsPage from './pages/ReportsPage';
import ProfilePage from './pages/ProfilePage';
import CompanyPage from './pages/CompanyPage';


function App() {
  const user = useAuthStore((state) => state.user);
  const checking = useAuthStore((state) => state.checking);
  const setUser = useAuthStore((state) => state.setUser);
  const clearUser = useAuthStore((state) => state.clearUser);

  useEffect(() => {
    api
      .get('/auth/me')
      .then(({ data }) => setUser(data))
      .catch(() => clearUser());
  }, [setUser, clearUser]);

  if (checking) return <p>Cargando...</p>

  return (
    <Routes>
      <Route 
        path="/login"
        element={user ? <Navigate to="/" replace /> : <LoginPage />}
      />

      <Route element={<ProtectedRoute />}>
        <Route element={<AppLayout />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/customers" element={<CustomersPage />} />
          <Route path="/customers/new" element={<CustomerFormPage />} />
          <Route path="/customers/:id/edit" element={<CustomerFormPage />} />

          <Route path="/items" element={<ItemsPage />} />
          <Route path="/items/new" element={<ItemFormPage />} />
          <Route path="/items/:id/edit" element={<ItemFormPage />} />

          <Route path="/suppliers" element={<SuppliersPage />} />
          <Route path="/suppliers/new" element={<SupplierFormPage />} />
          <Route path="/suppliers/:id/edit" element={<SupplierFormPage />} />

          <Route path="/property-administrators" element={<PropertyAdministratorsPage />} />
          <Route path="/property-administrators/new" element={<PropertyAdministratorFormPage />} />
          <Route path="/property-administrators/:id/edit" element={<PropertyAdministratorFormPage />} />

          <Route path="/sales-invoices" element={<SalesInvoicesPage />} />
          <Route path="/sales-invoices/new" element={<SalesInvoiceFormPage />} />
          <Route path="/sales-invoices/:id" element={<SalesInvoiceDetailPage />} />
          <Route path="/sales-invoices/:id/edit" element={<SalesInvoiceFormPage />} />

          <Route path="/purchase-invoices" element={<PurchaseInvoicesPage />} />
          <Route path="/purchase-invoices/new" element={<PurchaseInvoiceFormPage />} />
          <Route path="/purchase-invoices/:id" element={<PurchaseInvoiceDetailPage />} />
          <Route path="/purchase-invoices/:id/edit" element={<PurchaseInvoiceFormPage />} />

          <Route path="/reports" element={<ReportsPage />} />

          <Route path="/company" element={<CompanyPage />} />
          <Route path="/profile" element={<ProfilePage />} />
        </Route>
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
export default App
