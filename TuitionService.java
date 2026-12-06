import java.util.List;

public class TuitionService{
    private final StudentDAO dao = new StudentDAO();

    public Student getStudentById(String studentId){
        Student student = dao.findById(studentId);
        if(student == null)
            throw new TuitionException("Can't find student: " + studentId);
        return student;
    }

    // 1. Display
    public List<Student> getAllStudents(){
        return dao.findAll();
    }

    // 2. Add
    public void addStudent(Student student){
        if(student == null)
            throw new TuitionException("Student can't be null!");
        if(dao.findById(student.getStudentId()) != null)
            throw new TuitionException("Student ID already exists!");
        dao.insert(student);
    }

    // 3. Update
    public void updateStudent(String studentId, String fullName, String major, int credit){
        Student student = getStudentById(studentId);
        student.setFullName(fullName);
        student.setMajor(major);
        student.setCredit(credit);
        dao.update(student);
    }

    // 4. Delete
    public void deleteStudent(String studentId){
        getStudentById(studentId); // báo lỗi nếu không tồn tại
        dao.delete(studentId);
    }

    // 5. Search
    public Student searchById(String studentId){
        return dao.findById(studentId);
    }

    // 6. Invoice
    public TuitionInvoice createInvoice(String studentId){
        return new TuitionInvoice(getStudentById(studentId));
    }

    // 7. Pay
    public void payTuition(String studentId){
        getStudentById(studentId); // báo lỗi nếu không tồn tại
        if (!dao.markPaid(studentId))
            throw new TuitionException("Student already paid!");
    }
}