package id.co.bni.finstudio.common.persistence;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * Basis entity dengan ID yang ditentukan aplikasi (ULID / kode).
 * Tanpa ini Spring Data menganggap entity ber-ID sudah ada dan memakai {@code merge}, sehingga
 * insert duplikat diam-diam menjadi update. Python memakai {@code session.add} (INSERT, gagal jika duplikat).
 */
@MappedSuperclass
public abstract class AssignedIdEntity<ID> implements Persistable<ID> {

    @Transient
    private boolean isNew = true;

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }
}
