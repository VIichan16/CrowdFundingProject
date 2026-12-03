package org.example.persistence.DAO;

import java.sql.*;

/** JDBC 실행 및 결과 변환 공통 계층. 연결의 소유권은 호출자에게 있다. */
public final class JdbcDAO {
    private JdbcDAO() {}
    public static PreparedStatement stmt(Connection c,String sql,Object... args)throws SQLException{
        var p=c.prepareStatement(sql);try{for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);return p;}catch(SQLException e){p.close();throw e;}
    }
    public static int update(Connection c,String sql,Object... args)throws SQLException{try(var p=stmt(c,sql,args)){return p.executeUpdate();}}
    public static boolean exists(Connection c,String sql,Object... args)throws SQLException{try(var p=stmt(c,sql,args);var r=p.executeQuery()){return r.next();}}
    public static String rows(Connection c,String sql,Object... args)throws SQLException{
        try(var p=stmt(c,sql,args);var r=p.executeQuery()){
            var b=new StringBuilder();int n=r.getMetaData().getColumnCount();
            for(int i=1;i<=n;i++){if(i>1)b.append('\t');b.append(r.getMetaData().getColumnLabel(i));}
            while(r.next()){b.append('\n');for(int i=1;i<=n;i++){if(i>1)b.append('\t');String v=r.getString(i);if(v!=null)b.append(v.replace("\\","\\\\").replace("\t","\\t").replace("\r","\\r").replace("\n","\\n"));}}
            return b.toString();
        }
    }
}
