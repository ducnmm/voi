#!/usr/bin/env node
/**
 * Strategy A canonical venue catalog enrichment:
 * Upserts the 3 core Vietnamese areas (TP.HCM, Hà Nội, Đà Nẵng) and all 38 verified
 * badminton venues with district + coordinates + normalized aliases so Map pins and
 * Muse venue matching work cleanly.
 */
import "dotenv/config";
import { prisma } from "../dist/db/prisma.js";
import { normalizeVenueToken } from "../dist/services/venue-catalog.js";

const AREAS = [
  { code: "hcm", label: "TP. Hồ Chí Minh" },
  { code: "ha-noi", label: "Hà Nội" },
  { code: "da-nang", label: "Đà Nẵng" },
];

const VENUES = [
  // Đà Nẵng (6)
  { id: "venue-dn-alpha-era", name: "Alpha Era – Nguyễn Công Trứ", address: "179 Nguyễn Công Trứ, Đà Nẵng", district: "Sơn Trà", areaCode: "da-nang", lat: 16.0631, lng: 108.2341 },
  { id: "venue-dn-arena-1", name: "Arena 01 – Hoàng Văn Thái", address: "40 Hoàng Văn Thái, Đà Nẵng", district: "Liên Chiểu", areaCode: "da-nang", lat: 16.0658, lng: 108.1584 },
  { id: "venue-dn-arena-2", name: "Arena 02 – Hồ Hán Thương", address: "25 Hồ Hán Thương, Đà Nẵng", district: "Sơn Trà", areaCode: "da-nang", lat: 16.0908, lng: 108.2304 },
  { id: "venue-dn-betaera", name: "BetaEra – Nguyễn Tri Phương", address: "275 Nguyễn Tri Phương, Đà Nẵng", district: "Hải Châu", areaCode: "da-nang", lat: 16.0544, lng: 108.2098 },
  { id: "venue-dn-forfun", name: "Forfun – Hoàng Văn Thái", address: "102 Hoàng Văn Thái, Đà Nẵng", district: "Liên Chiểu", areaCode: "da-nang", lat: 16.0652, lng: 108.1552 },
  { id: "venue-dn-lam-gia", name: "Lâm Gia – Bàu Năng 11", address: "17 Bàu Năng 11, Đà Nẵng", district: "Liên Chiểu", areaCode: "da-nang", lat: 16.0706, lng: 108.1636 },
  // Hà Nội (9)
  { id: "venue-hn-bmc-nguyen-xien", name: "BMC – Nguyễn Xiển", address: "Ngõ 286 Nguyễn Xiển, Hà Nội", district: "Thanh Trì", areaCode: "ha-noi", lat: 20.9806, lng: 105.8114 },
  { id: "venue-hn-cta-phu-do", name: "CTA – Phú Đô", address: "78 Lê Quang Đạo, Hà Nội", district: "Nam Từ Liêm", areaCode: "ha-noi", lat: 21.0125, lng: 105.7689 },
  { id: "venue-hn-jqk", name: "JQK – Nguyễn Xiển", address: "300 Nguyễn Xiển, Hà Nội", district: "Thanh Trì", areaCode: "ha-noi", lat: 20.9794, lng: 105.8122 },
  { id: "venue-hn-kabuto-chien-thang", name: "Kabuto – Chiến Thắng", address: "261 Chiến Thắng, Hà Nội", district: "Hà Đông", areaCode: "ha-noi", lat: 20.9776, lng: 105.7924 },
  { id: "venue-hn-kingkong-vinh-tuy", name: "Kingkong – Vĩnh Tuy", address: "124 Vĩnh Tuy, Hà Nội", district: "Hai Bà Trưng", areaCode: "ha-noi", lat: 20.9985, lng: 105.8758 },
  { id: "venue-hn-maxping-dinh-cong", name: "Maxping – Định Công", address: "120 Định Công, Hà Nội", district: "Hoàng Mai", areaCode: "ha-noi", lat: 20.9852, lng: 105.8342 },
  { id: "venue-hn-phuc-long-le-van-luong", name: "Phúc Long – Lê Văn Lương", address: "Ngõ 27 Lê Văn Lương, Hà Nội", district: "Thanh Xuân", areaCode: "ha-noi", lat: 21.0056, lng: 105.8035 },
  { id: "venue-hn-phuc-long-le-van-thiem", name: "Phúc Long – Lê Văn Thiêm", address: "6 Lê Văn Thiêm, Hà Nội", district: "Thanh Xuân", areaCode: "ha-noi", lat: 21.0005, lng: 105.8004 },
  { id: "venue-hn-van-lang", name: "Văn Lang – Lê Thanh Nghị", address: "2 ngõ 121 Lê Thanh Nghị, Hà Nội", district: "Hai Bà Trưng", areaCode: "ha-noi", lat: 21.0018, lng: 105.8476 },
  // TP.HCM (23)
  { id: "venue-hcm-bao-ha", name: "Bảo Hà – Nguyễn Văn Lượng", address: "1D Nguyễn Văn Lượng, TP.HCM", district: "Gò Vấp", areaCode: "hcm", lat: 10.8388, lng: 106.6712 },
  { id: "venue-hcm-be-quang-trung", name: "BE Badminton – Quang Trung", address: "262/1 Quang Trung, TP.HCM", district: "Gò Vấp", areaCode: "hcm", lat: 10.8318, lng: 106.6669 },
  { id: "venue-hcm-binh-minh", name: "Bình Minh – Mã Lò", address: "310/3 Mã Lò, TP.HCM", district: "Bình Tân", areaCode: "hcm", lat: 10.7798, lng: 106.6042 },
  { id: "venue-hcm-coi-da", name: "Cối Đá – Xô Viết Nghệ Tĩnh", address: "818/34 Xô Viết Nghệ Tĩnh, TP.HCM", district: "Bình Thạnh", areaCode: "hcm", lat: 10.8132, lng: 106.7155 },
  { id: "venue-hcm-green-nguyen-xi", name: "Green Badminton – Nguyễn Xí", address: "154/9 Nguyễn Xí, TP.HCM", district: "Bình Thạnh", areaCode: "hcm", lat: 10.8165, lng: 106.7078 },
  { id: "venue-hcm-h3-le-quat", name: "H3 – Lê Quát", address: "2 Lê Quát, TP.HCM", district: "Tân Phú", areaCode: "hcm", lat: 10.7805, lng: 106.6252 },
  { id: "venue-hcm-hat-phan-huy-ich", name: "HAT – Phan Huy Ích", address: "44/14 Phan Huy Ích, TP.HCM", district: "Tân Bình", areaCode: "hcm", lat: 10.8295, lng: 106.6316 },
  { id: "venue-hcm-hung-phu-3", name: "Hưng Phú 3 – Bùi Minh Trực", address: "299 Bùi Minh Trực, TP.HCM", district: "Quận 8", areaCode: "hcm", lat: 10.7366, lng: 106.6542 },
  { id: "venue-hcm-hung-phu-4", name: "Hưng Phú 4 – Kinh Dương Vương", address: "532/3/31 Kinh Dương Vương, TP.HCM", district: "Bình Tân", areaCode: "hcm", lat: 10.7426, lng: 106.6184 },
  { id: "venue-hcm-kat", name: "KAT – Quang Trung", address: "1180/6 Quang Trung, TP.HCM", district: "Gò Vấp", areaCode: "hcm", lat: 10.8384, lng: 106.6476 },
  { id: "venue-hcm-minh-tam", name: "Minh Tâm – Phạm Văn Chiêu", address: "214/1 Phạm Văn Chiêu, TP.HCM", district: "Gò Vấp", areaCode: "hcm", lat: 10.8482, lng: 106.6524 },
  { id: "venue-hcm-nhom-ban", name: "Nhóm Bạn – Thoại Ngọc Hầu", address: "368–370 Thoại Ngọc Hầu, TP.HCM", district: "Tân Phú", areaCode: "hcm", lat: 10.7782, lng: 106.6382 },
  { id: "venue-hcm-nhu-nhien", name: "Như Nhiên – Bình Quới", address: "353/3 Bình Quới, TP.HCM", district: "Bình Thạnh", areaCode: "hcm", lat: 10.8188, lng: 106.7276 },
  { id: "venue-hcm-nq", name: "NQ – Huỳnh Tấn Phát", address: "888 Huỳnh Tấn Phát, TP.HCM", district: "Quận 7", areaCode: "hcm", lat: 10.7362, lng: 106.7335 },
  { id: "venue-hcm-phuc-loc", name: "Phúc Lộc – Đường số 20", address: "103/11B Đường số 20, TP.HCM", district: "Gò Vấp", areaCode: "hcm", lat: 10.8375, lng: 106.6878 },
  { id: "venue-hcm-sky-thu-duc", name: "Sky Thủ Đức – Nguyễn Xiển", address: "462/9 Nguyễn Xiển, TP.HCM", district: "Thủ Đức", areaCode: "hcm", lat: 10.8436, lng: 106.8278 },
  { id: "venue-hcm-smart-q12", name: "Smart Badminton – Quận 12", address: "2242/21 Quốc lộ 1A, TP.HCM", district: "Quận 12", areaCode: "hcm", lat: 10.8586, lng: 106.6258 },
  { id: "venue-hcm-tada-thanh-da", name: "Tada Thanh Đa – Bình Quới", address: "129/15 Bình Quới, TP.HCM", district: "Bình Thạnh", areaCode: "hcm", lat: 10.8165, lng: 106.7224 },
  { id: "venue-hcm-tan-phuc", name: "Tấn Phúc – Huỳnh Thiện Lộc", address: "36/48 Huỳnh Thiện Lộc, TP.HCM", district: "Tân Phú", areaCode: "hcm", lat: 10.7775, lng: 106.6341 },
  { id: "venue-hcm-thanh-yen", name: "Thanh Yến – Dương Bá Trạc", address: "294 Dương Bá Trạc, TP.HCM", district: "Quận 8", areaCode: "hcm", lat: 10.7462, lng: 106.6872 },
  { id: "venue-hcm-the-b-hoa-binh", name: "The B – Hòa Bình", address: "314–316 Hòa Bình, TP.HCM", district: "Tân Phú", areaCode: "hcm", lat: 10.7712, lng: 106.6316 },
  { id: "venue-hcm-the-b-hoang-van-thu", name: "The B – Hoàng Văn Thụ", address: "202B Hoàng Văn Thụ, TP.HCM", district: "Phú Nhuận", areaCode: "hcm", lat: 10.7998, lng: 106.6698 },
  { id: "venue-hcm-the-b-ung-van-khiem", name: "The B – Ung Văn Khiêm", address: "155–157 Ung Văn Khiêm, TP.HCM", district: "Bình Thạnh", areaCode: "hcm", lat: 10.8035, lng: 106.7192 },
];

async function main() {
  const now = new Date();
  for (const area of AREAS) {
    await prisma.communityArea.upsert({
      where: { code: area.code },
      update: { label: area.label, enabled: true },
      create: { code: area.code, label: area.label, enabled: true },
    });
  }

  for (const v of VENUES) {
    await prisma.venue.upsert({
      where: { id: v.id },
      update: {
        name: v.name,
        address: v.address,
        district: v.district,
        areaCode: v.areaCode,
        status: "VERIFIED",
        latitude: v.lat,
        longitude: v.lng,
        locationSource: "MANUAL",
        locationVerifiedAt: now,
        verifiedAt: now,
      },
      create: {
        id: v.id,
        name: v.name,
        address: v.address,
        district: v.district,
        areaCode: v.areaCode,
        status: "VERIFIED",
        latitude: v.lat,
        longitude: v.lng,
        locationSource: "MANUAL",
        locationVerifiedAt: now,
        verifiedAt: now,
      },
    });

    const normalizedName = normalizeVenueToken(v.name);
    await prisma.venueAlias.upsert({
      where: {
        venueId_normalizedName_normalizedAddress_areaCode_sourceId: {
          venueId: v.id,
          normalizedName,
          normalizedAddress: "",
          areaCode: v.areaCode,
          sourceId: "",
        },
      },
      update: { name: v.name, verifiedAt: now },
      create: {
        venueId: v.id,
        name: v.name,
        normalizedName,
        normalizedAddress: "",
        areaCode: v.areaCode,
        sourceId: "",
        verifiedAt: now,
      },
    });
  }

  console.log(`Enriched ${VENUES.length} canonical verified venues across ${AREAS.length} areas.`);
}

main()
  .catch((err) => {
    console.error(err);
    process.exitCode = 1;
  })
  .finally(() => prisma.$disconnect());
