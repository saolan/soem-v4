package com.saolan.soem.configuracion.modelo;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Tipo de documento (DOCUMENTO): supertipo de las especializaciones
 * exclusivas {@link DocuCaja}, {@link DocuEgre}, {@link DocuIngr},
 * {@link DocuMoviEgre}, {@link DocuMoviIngr} y {@link DocuTran}, que comparten
 * {@code documento_id} como PK y FK. Se mapea con herencia {@code JOINED} y
 * el discriminador {@code modulo_id}: el modulo del documento, un parametro
 * {@code Parametro-Modulos} ({@link ModuloDocumento}). Hibernate lo escribe
 * al insertar y resuelve con el la subclase; el modulo queda inmutable porque
 * es la clase Java. {@link #modulo} expone esa misma columna, de solo
 * lectura, para leer la descripcion del parametro.
 * <p>
 * Las tablas transaccionales referencian la especializacion, no esta tabla
 * ({@code EGRESO -> DOCU_EGRE}, {@code CAJA_MOVI -> DOCU_CAJA}...): sus
 * entidades podran apuntar directamente a la subclase.
 * <p>
 * La raiz es concreta para tolerar datos heredados sin especializacion (el
 * sistema anterior creaba el documento en dos pasos): su discriminador es
 * {@code NULL} ({@code "null"} es el valor especial de Hibernate). Sin
 * columnas de auditoria y con borrado logico por {@code estado}.
 * <p>
 * {@code documentoSupeId} se mapea como columna simple y no como
 * {@code @ManyToOne} a si misma: un proxy perezoso de la raiz no revela la
 * subclase real ({@code instanceof DocuEgre} fallaria) y sin bytecode
 * enhancement Hibernate podria devolver ese proxy en los listados. La FK
 * {@code fk_document_documento_document} sigue garantizando la integridad y el
 * Service valida existencia y ciclos.
 */
@Entity
@Table(name = "documento")
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "modulo_id", discriminatorType = DiscriminatorType.INTEGER)
@DiscriminatorValue("null")
public class Documento implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "documento_id")
    private Integer documentoId;

    @Column(name = "documento_supe_id")
    private Integer documentoSupeId;

    @Column(name = "descri", nullable = false, length = 100)
    private String descri;

    @Column(name = "numero", nullable = false)
    private Integer numero;

    @Column(name = "contab", nullable = false)
    private Boolean contab;

    @Column(name = "format", nullable = false, length = 255)
    private String format;

    @Column(name = "copias", nullable = false)
    private Short copias;

    @Column(name = "envia_correo", nullable = false)
    private Boolean enviaCorreo;

    @Column(name = "factor", nullable = false)
    private Short factor;

    @Column(name = "estado", nullable = false)
    private Boolean estado;

    /**
     * Parametro del modulo. De solo lectura: la columna la escribe el
     * discriminador. En un alta el Service asigna el parametro ya validado
     * para que la respuesta lleve su descripcion.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modulo_id", insertable = false, updatable = false)
    private Parametro modulo;

    public Integer getDocumentoId() {
        return documentoId;
    }

    public void setDocumentoId(Integer documentoId) {
        this.documentoId = documentoId;
    }

    public Integer getDocumentoSupeId() {
        return documentoSupeId;
    }

    public void setDocumentoSupeId(Integer documentoSupeId) {
        this.documentoSupeId = documentoSupeId;
    }

    public String getDescri() {
        return descri;
    }

    public void setDescri(String descri) {
        this.descri = descri;
    }

    public Integer getNumero() {
        return numero;
    }

    public void setNumero(Integer numero) {
        this.numero = numero;
    }

    public Boolean getContab() {
        return contab;
    }

    public void setContab(Boolean contab) {
        this.contab = contab;
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public Short getCopias() {
        return copias;
    }

    public void setCopias(Short copias) {
        this.copias = copias;
    }

    public Boolean getEnviaCorreo() {
        return enviaCorreo;
    }

    public void setEnviaCorreo(Boolean enviaCorreo) {
        this.enviaCorreo = enviaCorreo;
    }

    public Short getFactor() {
        return factor;
    }

    public void setFactor(Short factor) {
        this.factor = factor;
    }

    public Boolean getEstado() {
        return estado;
    }

    public void setEstado(Boolean estado) {
        this.estado = estado;
    }

    public Parametro getModulo() {
        return modulo;
    }

    public void setModulo(Parametro modulo) {
        this.modulo = modulo;
    }

    /**
     * Modulo ({@link ModuloDocumento}) que corresponde a la clase: cada
     * especializacion lo redefine con su valor de discriminador. {@code null}
     * en la raiz (documento heredado sin especializacion). No depende de
     * {@link #modulo}, asi que sirve tambien antes de persistir.
     */
    public Integer getModuloId() {
        return null;
    }

    /**
     * Igualdad por identificador persistente. Se define solo en la raiz y el
     * hash es constante para toda la jerarquia: un documento es el mismo
     * registro sin importar la subclase con que se cargue. Usa los getters (no
     * los campos) para funcionar tambien sobre proxies de las subclases.
     */
    @Override
    public boolean equals(Object otro) {
        if (this == otro) {
            return true;
        }
        if (!(otro instanceof Documento otroDocumento)) {
            return false;
        }
        return getDocumentoId() != null && getDocumentoId().equals(otroDocumento.getDocumentoId());
    }

    @Override
    public int hashCode() {
        return Documento.class.hashCode();
    }
}
