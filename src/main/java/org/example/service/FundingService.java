package org.example.service;

import org.example.persistence.DBConnection;
import org.example.common.BusinessException;
import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import static org.example.common.AppSupport.*;

public class FundingService {
    public static void test08ApplyReward() throws Exception {
        try (Connection conn = DBConnection.getConnection()) {
            long supporterId = findUserId(conn, SUPPORTER_ID);

            printOpenRewards(conn);

            int projectId = readInt("\n프로젝트 ID: ");
            int rewardId = readInt("리워드 ID: ");
            int quantity = readInt("수량: ");

            BigDecimal amount = applyReward(conn, supporterId, projectId, rewardId, quantity);

            System.out.println("리워드 신청 완료. 후원 금액: " + String.format("%,.0f원", amount));
        }
    }

    public static void printOpenRewards(Connection conn) throws SQLException {
        String sql = """
                SELECT p.project_id, p.project_name,
                       r.reward_id, r.reward_name, r.required_amount,
                       r.remaining_quantity
                FROM project p
                JOIN reward r ON p.project_id = r.project_id
                WHERE p.project_status = '진행중'
                ORDER BY p.project_id, r.reward_id
                """;

        System.out.println("\n========== 신청 가능한 리워드 ==========");

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Object remaining = rs.getObject("remaining_quantity");

                System.out.printf("프로젝트 %d %s | 리워드 %d %s | %,.0f원 | 잔여 %s%n",
                        rs.getInt("project_id"),
                        rs.getString("project_name"),
                        rs.getInt("reward_id"),
                        rs.getString("reward_name"),
                        rs.getBigDecimal("required_amount"),
                        remaining == null ? "제한 없음" : remaining + "개");
            }
        }
    }

    public static BigDecimal applyReward(
            Connection conn,
            long supporterId,
            int projectId,
            int rewardId,
            int quantity
    ) throws Exception {

        if (quantity <= 0) {
            throw new BusinessException("수량은 1 이상이어야 합니다.");
        }

        conn.setAutoCommit(false);

        try {
            // 1. 프로젝트 행 잠금 및 신청 가능 여부 확인
            String projectSql = """
                SELECT project_id
                FROM project
                WHERE project_id = ?
                  AND project_status = '진행중'
                  AND start_date <= CURRENT_DATE
                  AND end_date >= CURRENT_DATE
                FOR UPDATE
                """;

            if (!exists(conn, projectSql, projectId)) {
                throw new BusinessException(
                        "후원 가능한 진행 중 프로젝트가 아닙니다."
                );
            }

            // [14' 한 프로젝트 = 후원 1건] 이 프로젝트에 내 후원이 이미 있는지 확인한다.
            // 위에서 프로젝트 행을 잠갔으므로 같은 서포터의 요청이 동시에 와도 하나씩 처리되어 행이 두 개 생기지 않는다.
            // 같은 리워드면 기존 후원의 수량·금액을 늘리고(5번 UPDATE), 다른 리워드면 거절한다.
            Long existingFundingId = null;
            String mineSql = """
                SELECT funding_id, reward_id
                FROM funding
                WHERE project_id = ?
                  AND supporter_id = ?
                  AND funding_status = '후원완료'
                ORDER BY funding_id
                LIMIT 1
                FOR UPDATE
                """;

            try (PreparedStatement ps = conn.prepareStatement(mineSql)) {
                ps.setInt(1, projectId);
                ps.setLong(2, supporterId);

                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        long mineRewardId = rs.getLong("reward_id");
                        if (rs.wasNull() || mineRewardId != rewardId) {
                            throw new BusinessException(
                                    "이미 이 프로젝트의 다른 리워드를 신청했습니다. "
                                            + "리워드를 바꾸려면 후원을 취소한 뒤 다시 신청하세요."
                            );
                        }
                        existingFundingId = rs.getLong("funding_id");
                    }
                }
            }

            // [④ 서포터·배송지] 기본 배송지가 없으면 메이커가 보낼 곳을 알 수 없으므로 후원을 막는다.
            String addressSql = """
                SELECT 1
                FROM shipping_address
                WHERE user_id = ?
                  AND is_default = TRUE
                """;

            if (!exists(conn, addressSql, supporterId)) {
                throw new BusinessException(
                        "배송지가 없습니다. 마이페이지 > 개인 정보 수정에서 배송지를 먼저 등록하세요."
                );
            }

            // 2. 리워드 행 잠금 및 금액·재고 확인
            BigDecimal amount;
            Integer remaining;

            String rewardSql = """
                SELECT required_amount, remaining_quantity
                FROM reward
                WHERE reward_id = ?
                  AND project_id = ?
                FOR UPDATE
                """;

            try (PreparedStatement ps =
                         conn.prepareStatement(rewardSql)) {

                ps.setInt(1, rewardId);
                ps.setInt(2, projectId);

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new BusinessException(
                                "해당 프로젝트의 리워드를 찾을 수 없습니다."
                        );
                    }

                    amount = rs.getBigDecimal("required_amount")
                            .multiply(BigDecimal.valueOf(quantity));

                    int value = rs.getInt("remaining_quantity");
                    remaining = rs.wasNull() ? null : value;
                }
            }

            // 3. 잔여 수량 확인
            // remaining_quantity가 NULL이면 수량 제한 없음
            if (remaining != null && remaining < quantity) {
                throw new BusinessException(
                        "리워드 수량이 부족합니다. (잔여 "
                                + remaining + "개, 신청 "
                                + quantity + "개)"
                );
            }

            // 4. 수량 제한 리워드의 재고 차감
            if (remaining != null) {
                String updateSql = """
                    UPDATE reward
                    SET remaining_quantity = remaining_quantity - ?
                    WHERE reward_id = ?
                      AND project_id = ?
                      AND remaining_quantity >= ?
                    """;

                try (PreparedStatement ps =
                             conn.prepareStatement(updateSql)) {

                    ps.setInt(1, quantity);
                    ps.setInt(2, rewardId);
                    ps.setInt(3, projectId);
                    ps.setInt(4, quantity);

                    if (ps.executeUpdate() != 1) {
                        throw new BusinessException(
                                "리워드 수량이 부족합니다."
                        );
                    }
                }
            }

            // 5-1. [14'] 같은 리워드를 이미 후원했으면 새 행을 만들지 않고 기존 후원의 수량과 금액을 늘린다.
            //      후원일시와 배송지는 처음 신청한 값을 그대로 둔다.
            if (existingFundingId != null) {
                String addSql = """
                    UPDATE funding
                    SET quantity = quantity + ?,
                        funding_amount = funding_amount + ?
                    WHERE funding_id = ?
                      AND funding_status = '후원완료'
                    """;

                try (PreparedStatement ps = conn.prepareStatement(addSql)) {
                    ps.setInt(1, quantity);
                    ps.setBigDecimal(2, amount);
                    ps.setLong(3, existingFundingId);

                    if (ps.executeUpdate() != 1) {
                        throw new BusinessException("기존 후원에 수량을 추가하지 못했습니다.");
                    }
                }

                conn.commit();
                return amount;
            }

            // 5-2. 처음 후원이면 기본 배송지와 함께 펀딩 기록 저장
            String fundingSql = """
                INSERT INTO funding
                (
                    supporter_id,
                    project_id,
                    reward_id,
                    address_id,
                    funding_amount,
                    quantity
                )
                VALUES (
                    ?, ?, ?,
                    (
                        SELECT address_id
                        FROM shipping_address
                        WHERE user_id = ?
                          AND is_default = TRUE
                        LIMIT 1
                    ),
                    ?, ?
                )
                """;

            try (PreparedStatement ps =
                         conn.prepareStatement(fundingSql)) {

                ps.setLong(1, supporterId);
                ps.setInt(2, projectId);
                ps.setInt(3, rewardId);
                ps.setLong(4, supporterId);
                ps.setBigDecimal(5, amount);
                ps.setInt(6, quantity);

                ps.executeUpdate();
            }

            // 6. 모든 작업 성공 시 커밋
            conn.commit();

            return amount;

        } catch (Exception e) {
            // 오류 발생 시 재고 차감 및 펀딩 기록 롤백
            conn.rollback();
            throw e;

        } finally {
            conn.setAutoCommit(true);
        }
    }

    public static void test10ConcurrencyControl() throws Exception {
        try (Connection conn = DBConnection.getConnection()) {

            // 1. 수량 한정 리워드 목록
            String rewardSql = """
                    SELECT p.project_id, p.project_name,
                           r.reward_id, r.reward_name, r.required_amount,
                           r.remaining_quantity
                    FROM project p
                    JOIN reward r ON p.project_id = r.project_id
                    WHERE p.project_status = '진행중'
                      AND r.remaining_quantity IS NOT NULL
                    ORDER BY r.reward_id
                    """;

            System.out.println("\n========== 수량 한정 리워드 ==========");

            List<Integer> rewardIds = new ArrayList<>();

            try (PreparedStatement ps = conn.prepareStatement(rewardSql);
                 ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {
                    rewardIds.add(rs.getInt("reward_id"));

                    System.out.printf("리워드 %d %s (프로젝트 %d %s) | 1개당 %,.0f원 | 잔여 %d개%n",
                            rs.getInt("reward_id"),
                            rs.getString("reward_name"),
                            rs.getInt("project_id"),
                            rs.getString("project_name"),
                            rs.getBigDecimal("required_amount"),
                            rs.getInt("remaining_quantity"));
                }
            }

            int rewardId = readInt("\n리워드 ID: ");

            // 목록에 없는 번호는 수량을 묻기 전에 바로 거부
            if (!rewardIds.contains(rewardId)) {
                throw new BusinessException("잘못된 리워드 번호입니다: " + rewardId
                        + " (위 목록의 리워드 ID를 입력하세요)");
            }

            int quantity = readInt("신청 수량: ");

            int projectId;

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT project_id, remaining_quantity FROM reward WHERE reward_id = ?")) {
                ps.setInt(1, rewardId);

                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next() || rs.getObject("remaining_quantity") == null) {
                        throw new BusinessException("수량 한정 리워드가 아닙니다.");
                    }

                    projectId = rs.getInt("project_id");
                }
            }

            // 2. 기존 후원 이력과 무관하게 후원자 계정 1명 선택(추가 후원 허용)
            long supporterId;

            try (PreparedStatement ps = conn.prepareStatement("""
                    SELECT u.id
                    FROM users u
                    WHERE u.role = 'SUPPORTER'
                    ORDER BY u.id
                    LIMIT 1
                    """)) {
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new BusinessException(
                                "신청할 수 있는 서포터 계정이 없습니다. initDB를 다시 실행하세요.");
                    }

                    supporterId = rs.getLong("id");
                }
            }

            // 3. 신청
            //    성공: 펀딩 기록 +1, 잔여 수량 감소 / 실패: 둘 다 변화 없음 (롤백)
            //    결과는 Workbench에서 reward, funding 테이블로 확인

            String remainingSql = "SELECT remaining_quantity FROM reward WHERE reward_id = ?";
            int remainingBefore = countRows(conn, remainingSql, rewardId);

            try {
                BigDecimal amount = applyReward(conn, supporterId,
                        projectId, rewardId, quantity);
                int remainingAfter = countRows(conn, remainingSql, rewardId);
                System.out.printf("%n결과: 성공 - 후원 금액 %,.0f원 (잔여 %d개 → %d개, 신청 %d개)%n",
                        amount, remainingBefore, remainingAfter, quantity);
            } catch (BusinessException e) {
                System.out.println("\n결과: 실패 - " + e.getMessage());
            }
        }
    }
}