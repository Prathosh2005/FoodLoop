import { Badge } from '../ui';
import { getDonationStatusMeta } from '../../utils/donationUtils';

export function DonationStatusBadge({ status }) {
  const meta = getDonationStatusMeta(status);
  return <Badge variant={meta.variant}>{meta.label}</Badge>;
}
