package org.example.persistence;

import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * [N3] MyBatis SqlSessionFactory를 한 번만 만들어 공유한다.
 * 접속 정보는 DBConnection과 같은 db.properties(DRIVER_CLASS, DB_CONNECTION_URL, DB_USER, DB_PWD)를 쓴다.
 * 연결은 MyBatis POOLED 데이터소스가 재사용한다.
 */
public final class MyBatisConnectionFactory {
    private static final SqlSessionFactory FACTORY = build();

    private MyBatisConnectionFactory() {
    }

    private static SqlSessionFactory build() {
        Properties props = new Properties();
        try (InputStream in = MyBatisConnectionFactory.class.getClassLoader().getResourceAsStream("db.properties")) {
            if (in == null) throw new IllegalStateException("src/main/resources/db.properties 파일을 찾을 수 없습니다.");
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("DB 설정을 불러오지 못했습니다: " + e.getMessage(), e);
        }
        try (Reader config = Resources.getResourceAsReader("mybatis-config.xml")) {
            return new SqlSessionFactoryBuilder().build(config, props);
        } catch (IOException e) {
            throw new IllegalStateException("mybatis-config.xml을 읽지 못했습니다: " + e.getMessage(), e);
        }
    }

    /** 조회용 세션. try-with-resources로 닫는다. */
    public static SqlSession openSession() {
        return FACTORY.openSession(true);
    }
}
