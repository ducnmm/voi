#!/usr/bin/env node
/**
 * Idempotently seeds realistic sample Vietnamese community listings + canonical venues
 * for local UI Atlas screenshots and Simulator testing.
 */
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "../..");
const require = createRequire(path.join(ROOT, "apps/api/package.json"));
const { PrismaClient } = require("@prisma/client");

const db = new PrismaClient({ log: [] });

async function main() {
  const now = Date.now();
  const hour = 3_600_000;
  const at = (h) => new Date(now + h * hour);

  const source = await db.communitySource.upsert({
    where: { id: "atlas-community-source" },
    update: { publicEnabled: true, ingestEnabled: true },
    create: {
      id: "atlas-community-source",
      externalGroupId: "atlas-badminton-hcm",
      name: "Cộng đồng cầu lông Sài Gòn",
      url: "https://www.facebook.com/groups/atlas-badminton-hcm/",
      publicEnabled: true,
      ingestEnabled: true,
    },
  });

  await db.communityArea.upsert({
    where: { code: "hcm" },
    update: { label: "TP. Hồ Chí Minh", enabled: true },
    create: { code: "hcm", label: "TP. Hồ Chí Minh", enabled: true },
  });

  const venues = [
    {
      id: "atlas-venue-ky-hoa",
      name: "CLB Cầu Lông Kỳ Hòa",
      address: "238 Đường 3/2, Phường 12, Quận 10, TP.HCM",
      district: "Quận 10",
      areaCode: "hcm",
      latitude: 10.7726,
      longitude: 106.6703,
    },
    {
      id: "atlas-venue-binh-trieu",
      name: "Sân Cầu Lông Bình Triệu",
      address: "Quốc lộ 13, Bình Thạnh, TP.HCM",
      district: "Bình Thạnh",
      areaCode: "hcm",
      latitude: 10.8247,
      longitude: 106.7155,
    },
    {
      id: "atlas-venue-tt-thu-duc",
      name: "Sân Cầu Lông T&T Thủ Đức",
      address: "Đường số 12, TP. Thủ Đức, TP.HCM",
      district: "Thủ Đức",
      areaCode: "hcm",
      latitude: 10.8498,
      longitude: 106.7717,
    },
  ];

  for (const v of venues) {
    await db.venue.upsert({
      where: { id: v.id },
      update: {
        name: v.name,
        address: v.address,
        district: v.district,
        areaCode: v.areaCode,
        latitude: v.latitude,
        longitude: v.longitude,
        status: "VERIFIED",
        locationSource: "MANUAL",
        locationVerifiedAt: new Date(),
        verifiedAt: new Date(),
      },
      create: {
        ...v,
        status: "VERIFIED",
        locationSource: "MANUAL",
        locationVerifiedAt: new Date(),
        verifiedAt: new Date(),
      },
    });
  }

  const samples = [
    {
      id: "atlas-community-1",
      sourcePostId: "1000001",
      title: "Giao lưu tối mai — CLB Kỳ Hòa Q10",
      description:
        "Nhóm tuyển thêm 3 bạn đánh đôi trình độ TBY – TB. Sân thảm mới, cầu Thành Công, chia đều vui vẻ.",
      startsAt: at(22),
      endsAt: at(24),
      venueId: "atlas-venue-ky-hoa",
      skillLevels: ["TBY", "TB_MINUS", "TB"],
      feeVnd: 75000,
      requestedPlayers: 3,
      organizerName: "Minh Tuấn",
      hostPhone: "0909123456",
      sourceStatus: "RECRUITING",
    },
    {
      id: "atlas-community-2",
      sourcePostId: "1000002",
      title: "Kèo sáng cuối tuần Bình Thạnh — Mới chơi & Yếu",
      description:
        "Kèo nhẹ nhàng sáng Thứ 7 cho anh chị em mới chơi đến Yếu, ưu tiên vui vẻ hòa đồng.",
      startsAt: at(36),
      endsAt: at(38),
      venueId: "atlas-venue-binh-trieu",
      skillLevels: ["NEWBIE", "YEU"],
      feeVnd: null, // Hiển thị: Thương lượng
      requestedPlayers: 4,
      organizerName: "Thu Hà",
      hostPhone: "0912345678",
      sourceStatus: "RECRUITING",
    },
    {
      id: "atlas-community-3",
      sourcePostId: "1000003",
      title: "Tuyển vãng lai đánh đôi TB+ – Khá Thủ Đức",
      description: "2 sân liền kề, tuyển 2 bạn TB+ đến Khá giao lưu 2 tiếng.",
      startsAt: at(48),
      endsAt: at(50),
      venueId: "atlas-venue-tt-thu-duc",
      skillLevels: ["TB_PLUS", "TBK", "KHA"],
      feeVnd: 85000,
      requestedPlayers: 2,
      organizerName: "Quốc Bảo",
      hostPhone: "0988776655",
      sourceStatus: "RECRUITING",
    },
  ];

  for (const item of samples) {
    const data = {
      sourceId: source.id,
      sourcePostId: item.sourcePostId,
      sourceUrl: `https://www.facebook.com/groups/atlas-badminton-hcm/posts/${item.sourcePostId}/`,
      title: item.title,
      description: item.description,
      startsAt: item.startsAt,
      endsAt: item.endsAt,
      timeZone: "Asia/Ho_Chi_Minh",
      venueId: item.venueId,
      skillLevels: item.skillLevels,
      feeVnd: item.feeVnd,
      requestedPlayers: item.requestedPlayers,
      organizerName: item.organizerName,
      hostPhone: item.hostPhone,
      sourcePostedAt: at(-2),
      observedAt: at(-0.2),
      lastVerifiedAt: at(-0.2),
      publishedAt: at(-1),
      publicationStatus: "PUBLISHED",
      sourceStatus: item.sourceStatus,
    };
    await db.communityListing.upsert({
      where: { id: item.id },
      update: data,
      create: { id: item.id, ...data },
    });
  }

  console.log(`Seeded ${samples.length} sample community listings.`);
}

main()
  .catch((err) => {
    console.warn("Community seed warning:", err.message);
  })
  .finally(() => db.$disconnect());
