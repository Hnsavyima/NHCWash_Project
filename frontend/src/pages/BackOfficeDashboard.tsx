import BackOfficeLayout from "@/components/layouts/BackOfficeLayout";
import { useAuth } from "@/auth/AuthContext";
import { isAdmin } from "@/auth/roles";
import AdminDashboard from "@/pages/AdminDashboard";
import EmployeeDashboard from "@/pages/EmployeeDashboard";

const BackOfficeDashboard = () => {
  const { user } = useAuth();
  const showAdmin = isAdmin(user?.roles);

  return (
    <BackOfficeLayout>
      {showAdmin ? <AdminDashboard /> : <EmployeeDashboard />}
    </BackOfficeLayout>
  );
};

export default BackOfficeDashboard;
