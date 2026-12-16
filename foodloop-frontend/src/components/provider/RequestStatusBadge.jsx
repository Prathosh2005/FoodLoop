import { Badge } from '../ui';
import { getRequestStatusMeta } from '../../utils/donationRequestUtils';

export function RequestStatusBadge({ status }) {
  const meta = getRequestStatusMeta(status);
  return <Badge variant={meta.variant}>{meta.label}</Badge>;
}
