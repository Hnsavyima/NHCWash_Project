import { Navigate, useLocation } from "react-router-dom";

/** Maps old `/admin/*` URLs to `/backoffice/*` after RBAC unification. */
export default function AdminLegacyRedirect() {
  const { pathname } = useLocation();
  if (pathname === "/admin" || pathname === "/admin/") {
    return <Navigate to="/backoffice" replace />;
  }
  const target = pathname.replace(/^\/admin/, "/backoffice");
  return <Navigate to={target} replace />;
}
