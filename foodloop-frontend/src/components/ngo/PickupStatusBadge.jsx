import { Badge } from '../ui';
import { getPickupStatusMeta } from '../../utils/ngoPickupUtils';

export function PickupStatusBadge({ status }) {
  const meta = getPickupStatusMeta(status);
  return <Badge variant={meta.variant}>{meta.label}</Badge>;
}
