import { prisma } from "../db/prisma.js";

const DAY = 86400000;

/** Clean up expired ingest logs, strip personal contact info on old listings, never touch native sessions/users. */
export async function runCommunityRetention(
  now = new Date(),
  actor = "retention-worker"
) {
  const thirtyDays = new Date(now.getTime() - 30 * DAY);
  const ninetyDays = new Date(now.getTime() - 90 * DAY);

  return prisma.$transaction(
    async (tx) => {
      const [lock] = await tx.$queryRaw<{ locked: boolean }[]>`
        SELECT pg_try_advisory_xact_lock(18081501) AS locked
      `;
      if (!lock?.locked) {
        return {
          skipped: true,
          operationsDeleted: 0,
          listingsAnonymized: 0,
          reportsCleared: 0,
        };
      }

      const operations = await tx.communityIngestOperation.deleteMany({
        where: { createdAt: { lt: thirtyDays } },
      });

      const listings = await tx.communityListing.updateMany({
        where: {
          startsAt: { lt: ninetyDays },
          OR: [
            { publicationStatus: { not: "SUPPRESSED" } },
            { organizerName: { not: null } },
            { hostPhone: { not: null } },
            { description: { not: null } },
          ],
        },
        data: {
          publicationStatus: "SUPPRESSED",
          description: null,
          organizerName: null,
          hostPhone: null,
        },
      });

      const reports = await tx.communityListingReport.updateMany({
        where: {
          createdAt: { lt: ninetyDays },
          OR: [
            { note: { not: null } },
            { reporterContact: { not: null } },
            { resolutionNote: { not: null } },
          ],
        },
        data: { note: null, reporterContact: null, resolutionNote: null },
      });

      const result = {
        skipped: false,
        operationsDeleted: operations.count,
        listingsAnonymized: listings.count,
        reportsCleared: reports.count,
      };

      if (operations.count + listings.count + reports.count > 0) {
        await tx.communityAuditLog.create({
          data: {
            actor,
            action: "retention",
            targetType: "catalogue",
            targetId: "community",
            details: result,
          },
        });
      }

      return result;
    },
    { timeout: 30000 }
  );
}
