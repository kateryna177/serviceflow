import { Route, Routes } from 'react-router-dom'
import { Layout } from './Layout'
import { RequireAuth } from './RequireAuth'
import { AdminUsersPage } from './pages/AdminUsersPage'
import { CatalogPage } from './pages/CatalogPage'
import { DashboardPage } from './pages/DashboardPage'
import { KpiPage } from './pages/KpiPage'
import { LoginPage } from './pages/LoginPage'
import { MyDayPage } from './pages/MyDayPage'
import { MyRequestsPage } from './pages/MyRequestsPage'
import { NewRequestPage } from './pages/NewRequestPage'
import { NotificationsPage } from './pages/NotificationsPage'
import { PlanningPage } from './pages/PlanningPage'
import { RequestDetailPage } from './pages/RequestDetailPage'
import { RequestsQueuePage } from './pages/RequestsQueuePage'
import { SchedulePage } from './pages/SchedulePage'
import { SparePartsPage } from './pages/SparePartsPage'
import { RegisterPage } from './pages/RegisterPage'
import { TechnicianDetailPage } from './pages/TechnicianDetailPage'
import { TechniciansPage } from './pages/TechniciansPage'

export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/" element={<RequireAuth><DashboardPage /></RequireAuth>} />
        <Route path="/admin/users" element={<RequireAuth roles={['ADMIN']}><AdminUsersPage /></RequireAuth>} />
        <Route path="/admin/catalog" element={<RequireAuth roles={['ADMIN']}><CatalogPage /></RequireAuth>} />
        <Route path="/technicians" element={<RequireAuth roles={['ADMIN', 'DISPATCHER']}><TechniciansPage /></RequireAuth>} />
        <Route path="/technicians/:id" element={<RequireAuth roles={['ADMIN', 'DISPATCHER']}><TechnicianDetailPage /></RequireAuth>} />
        <Route path="/my-requests" element={<RequireAuth roles={['CUSTOMER']}><MyRequestsPage /></RequireAuth>} />
        <Route path="/requests/new" element={<RequireAuth roles={['CUSTOMER']}><NewRequestPage /></RequireAuth>} />
        <Route path="/requests" element={<RequireAuth roles={['ADMIN', 'DISPATCHER']}><RequestsQueuePage /></RequireAuth>} />
        <Route path="/requests/:id" element={<RequireAuth><RequestDetailPage /></RequireAuth>} />
        <Route path="/schedule" element={<RequireAuth roles={['ADMIN', 'DISPATCHER']}><SchedulePage /></RequireAuth>} />
        <Route path="/planning" element={<RequireAuth roles={['ADMIN', 'DISPATCHER']}><PlanningPage /></RequireAuth>} />
        <Route path="/kpi" element={<RequireAuth roles={['ADMIN', 'DISPATCHER']}><KpiPage /></RequireAuth>} />
        <Route path="/notifications" element={<RequireAuth><NotificationsPage /></RequireAuth>} />
        <Route path="/my-day" element={<RequireAuth roles={['TECHNICIAN']}><MyDayPage /></RequireAuth>} />
        <Route path="/spare-parts" element={<RequireAuth roles={['TECHNICIAN', 'ADMIN', 'DISPATCHER']}><SparePartsPage /></RequireAuth>} />
        <Route path="*" element={<p className="muted center">Page not found.</p>} />
      </Route>
    </Routes>
  )
}
