package com.saolan.soem.configuracion.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/**
 * Documento de egreso/venta (DOCU_EGRE): facturas, notas de credito, notas
 * de entrega, proformas. Lo referencian {@code EGRESO} y
 * {@code CAJA_DOCU_EGRE}.
 * <p>
 * {@link #dimm} es el tipo de comprobante autorizado del SRI
 * ({@code DIMM.tabla_refe = 'Tabla4'}); {@code tipoComp} es el codigo de
 * Tabla4 que se informa en el anexo, que no siempre coincide con el de
 * {@code dimm} (p. ej. '18' en ventas).
 */
@Entity
@Table(name = "docu_egre")
@PrimaryKeyJoinColumn(name = "documento_id")
@DiscriminatorValue("" + ModuloDocumento.EGRESO_VENTAS)
public class DocuEgre extends Documento {

    private static final long serialVersionUID = 1L;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dimm_id", nullable = false)
    private Dimm dimm;

    @Column(name = "tipo_comp", nullable = false, length = 4)
    private String tipoComp;

    @Column(name = "maximo_regi", nullable = false)
    private Short maximoRegi;

    @Column(name = "genera_anex", nullable = false)
    private Boolean generaAnex;

    @Column(name = "genera_cxc", nullable = false)
    private Boolean generaCxc;

    @Column(name = "genera_impu", nullable = false)
    private Boolean generaImpu;

    @Column(name = "afecta_caja", nullable = false)
    private Boolean afectaCaja;

    @Column(name = "docume_elec", nullable = false, length = 32)
    private String documeElec;

    @Column(name = "ambien", nullable = false, length = 1)
    private String ambien;

    @Column(name = "tipo_emis", nullable = false, length = 1)
    private String tipoEmis;

    @Column(name = "forma2", length = 255)
    private String forma2;

    @Column(name = "impres_desc", length = 100)
    private String impresDesc;

    @Column(name = "imprim_dire", nullable = false)
    private Boolean imprimDire;

    public Dimm getDimm() {
        return dimm;
    }

    public void setDimm(Dimm dimm) {
        this.dimm = dimm;
    }

    public String getTipoComp() {
        return tipoComp;
    }

    public void setTipoComp(String tipoComp) {
        this.tipoComp = tipoComp;
    }

    public Short getMaximoRegi() {
        return maximoRegi;
    }

    public void setMaximoRegi(Short maximoRegi) {
        this.maximoRegi = maximoRegi;
    }

    public Boolean getGeneraAnex() {
        return generaAnex;
    }

    public void setGeneraAnex(Boolean generaAnex) {
        this.generaAnex = generaAnex;
    }

    public Boolean getGeneraCxc() {
        return generaCxc;
    }

    public void setGeneraCxc(Boolean generaCxc) {
        this.generaCxc = generaCxc;
    }

    public Boolean getGeneraImpu() {
        return generaImpu;
    }

    public void setGeneraImpu(Boolean generaImpu) {
        this.generaImpu = generaImpu;
    }

    public Boolean getAfectaCaja() {
        return afectaCaja;
    }

    public void setAfectaCaja(Boolean afectaCaja) {
        this.afectaCaja = afectaCaja;
    }

    public String getDocumeElec() {
        return documeElec;
    }

    public void setDocumeElec(String documeElec) {
        this.documeElec = documeElec;
    }

    public String getAmbien() {
        return ambien;
    }

    public void setAmbien(String ambien) {
        this.ambien = ambien;
    }

    public String getTipoEmis() {
        return tipoEmis;
    }

    public void setTipoEmis(String tipoEmis) {
        this.tipoEmis = tipoEmis;
    }

    public String getForma2() {
        return forma2;
    }

    public void setForma2(String forma2) {
        this.forma2 = forma2;
    }

    public String getImpresDesc() {
        return impresDesc;
    }

    public void setImpresDesc(String impresDesc) {
        this.impresDesc = impresDesc;
    }

    public Boolean getImprimDire() {
        return imprimDire;
    }

    public void setImprimDire(Boolean imprimDire) {
        this.imprimDire = imprimDire;
    }

    @Override
    public Integer getModuloId() {
        return ModuloDocumento.EGRESO_VENTAS;
    }
}
